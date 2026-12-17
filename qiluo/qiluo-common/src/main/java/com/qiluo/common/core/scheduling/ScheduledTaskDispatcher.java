package com.qiluo.common.core.scheduling;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.scheduling.support.PeriodicTrigger;
import org.springframework.stereotype.Component;
import com.qiluo.common.exception.ServiceException;

/**
 * 并发定时任务调度器（引擎核心）：
 *
 * <ul>
 * <li><b>并发</b>：专用线程池（默认 8）承载多任务并行，任务之间互不阻塞；</li>
 * <li><b>准确</b>：节点内 SERIAL 串行 + 集群级分布式锁互斥，一次触发一个执行、一个执行只发生在集群一处；</li>
 * <li><b>隔离</b>：handler 异常/超时只记录不扩散（一个坏任务拖不垮调度器与其他任务）；</li>
 * <li><b>可观测</b>：每次执行（含跳过）都产出 {@link TaskRunRecord} 通知 {@link ScheduledTaskListener}。</li>
 * </ul>
 *
 * 触发语义说明：CRON 错过的触发点不补跑（Spring 语义，防止停机后爆发式补跑）；
 * FIXED_RATE 延误会紧凑补跑；FIXED_DELAY 天然不叠加。超时为观察态（记录 TIMEOUT，
 * 不中断业务线程），避免强杀线程造成数据错乱。
 *
 * @author qiluo
 */
@Component
public class ScheduledTaskDispatcher implements ScheduledTaskRegistry.TaskRegistryListener, DisposableBean
{
    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskDispatcher.class);

    private final ThreadPoolTaskScheduler scheduler;

    private final ScheduledTaskRegistry registry;

    private final ScheduledTaskCoordinator coordinator;

    private final ApplicationContext applicationContext;

    private final List<ScheduledTaskListener> listeners;

    private final SchedulingProperties properties;

    /** taskKey -> 调度期句柄（取消用） */
    private final Map<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();

    /** taskKey -> 已解析的 handler（避免每次执行做容器查询） */
    private final Map<String, ScheduledTaskHandler> handlerCache = new ConcurrentHashMap<>();

    /** 配置错误（handler 缺失 / cron 非法）的任务键：不调度、每次触发直接落 FAILED */
    private final Set<String> brokenTasks = ConcurrentHashMap.newKeySet();

    @Autowired
    public ScheduledTaskDispatcher(ScheduledTaskRegistry registry, ScheduledTaskCoordinator coordinator,
            ApplicationContext applicationContext, SchedulingProperties properties,
            ObjectProvider<List<ScheduledTaskListener>> listenersProvider)
    {
        this.registry = registry;
        this.coordinator = coordinator;
        this.applicationContext = applicationContext;
        this.properties = properties;
        // 监听为可选 SPI：无实现时（精简依赖场景）调度器照常工作
        this.listeners = listenersProvider.getIfAvailable(List::of);
        this.scheduler = new ThreadPoolTaskScheduler();
        this.scheduler.setPoolSize(properties.getPoolSize());
        this.scheduler.setThreadNamePrefix("ql-job-");
        this.scheduler.setWaitForTasksToCompleteOnShutdown(true);
        this.scheduler.setAwaitTerminationSeconds(60);
        this.scheduler.setErrorHandler(t -> log.error("调度器线程异常", t));
        this.scheduler.initialize();
    }

    @PostConstruct
    public void init()
    {
        // 启动同步：程序化早于本 Bean 注册的任务在这里入册调度
        for (ScheduledTask task : registry.list())
        {
            onTaskChanged(task);
        }
        log.info("定时任务调度器就绪：线程池 {}，节点 {}，锁降级策略 {}，当前任务 {} 个",
                properties.getPoolSize(), NodeIdHolder.get(), properties.getLockFailStrategy(), futures.size());
    }

    @Override
    public void onTaskChanged(ScheduledTask task)
    {
        String taskKey = task.getTaskKey();
        cancel(taskKey);
        if (!properties.isEnabled())
        {
            log.info("调度引擎总开关关闭，任务未调度：{}", taskKey);
            return;
        }
        if (!task.isEnabled())
        {
            brokenTasks.remove(taskKey);
            return;
        }
        if (resolveHandler(task) == null)
        {
            brokenTasks.add(taskKey);
            log.error("任务执行器 Bean 不存在，拒绝调度：{}（{}）", taskKey, task.getHandlerBean());
            return;
        }
        Trigger trigger;
        try
        {
            trigger = buildTrigger(task);
        }
        catch (RuntimeException e)
        {
            brokenTasks.add(taskKey);
            log.error("任务触发配置非法，拒绝调度：{}，{}", taskKey, e.getMessage());
            return;
        }
        brokenTasks.remove(taskKey);
        ScheduledFuture<?> future = scheduler.schedule(() -> runOnce(task, TaskTriggerSource.SCHEDULE), trigger);
        futures.put(taskKey, future);
    }

    @Override
    public void onTaskRemoved(String taskKey)
    {
        brokenTasks.remove(taskKey);
        handlerCache.remove(taskKey);
        cancel(taskKey);
    }

    /**
     * 手动触发（管理页执行一次）：提交到调度线程池执行并同步等待结果，
     * 与定时触发走同一套准入控制，不会与在跑的定时执行撞车。
     */
    public TaskRunRecord triggerNow(String taskKey)
    {
        ScheduledTask task = registry.get(taskKey);
        if (task == null)
        {
            throw new ServiceException("任务不存在：" + taskKey);
        }
        if (!task.isEnabled())
        {
            log.info("手动触发已停用任务，记录跳过：{}", taskKey);
            TaskRunRecord skipped = TaskRunRecord.skipped(TaskSkipCode.DISABLED, "任务已停用，未执行");
            finish(task, new TaskExecutionContext(taskKey, TaskTriggerSource.MANUAL,
                    System.currentTimeMillis()), skipped, System.currentTimeMillis(), null);
            return skipped;
        }
        CompletableFuture<TaskRunRecord> future = CompletableFuture.supplyAsync(
                () -> runOnce(task, TaskTriggerSource.MANUAL), scheduler);
        try
        {
            return future.get(properties.getManualWaitSeconds(), TimeUnit.SECONDS);
        }
        catch (TimeoutException e)
        {
            log.warn("手动触发等待响应超时（{}s），任务仍在后台执行：{}", properties.getManualWaitSeconds(), taskKey);
            TaskRunRecord record = new TaskRunRecord();
            record.setOutcome(TaskOutcome.SUCCESS);
            record.setStartTime(System.currentTimeMillis());
            record.setEndTime(System.currentTimeMillis());
            record.setDurationMs(0L);
            record.setMessage("已提交后台执行（等待响应超时）");
            return record;
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new ServiceException("手动触发被中断：" + taskKey);
        }
        catch (Exception e)
        {
            throw new ServiceException("手动触发失败：" + taskKey + "，" + e.getMessage());
        }
    }

    /**
     * 执行一次（定时/手动统一入口）：准入 → 执行 → 退出 → 记录，全程不向上抛异常。
     */
    public TaskRunRecord runOnce(ScheduledTask task, TaskTriggerSource source)
    {
        TaskExecutionContext ctx = new TaskExecutionContext(task.getTaskKey(), source, System.currentTimeMillis());
        long start = System.currentTimeMillis();
        if (brokenTasks.contains(task.getTaskKey()))
        {
            TaskRunRecord record = TaskRunRecord.failed("任务配置错误（执行器缺失或触发非法）："
                    + task.getHandlerBean() + " / " + task.getCronExpr());
            finish(task, ctx, record, start, null);
            return record;
        }
        ScheduledTaskHandler handler = resolveHandler(task);
        if (handler == null)
        {
            brokenTasks.add(task.getTaskKey());
            TaskRunRecord record = TaskRunRecord.skipped(TaskSkipCode.NO_HANDLER, "执行器 Bean 不存在：" + task.getHandlerBean());
            finish(task, ctx, record, start, null);
            return record;
        }
        ScheduledTaskCoordinator.Admission admission = coordinator.admit(task, ctx);
        if (!admission.isAllowed())
        {
            log.info("任务本次触发跳过：{}，原因={} {}", task.getTaskKey(), admission.getSkipCode(),
                    admission.getSkipReason());
            TaskRunRecord record = TaskRunRecord.skipped(admission.getSkipCode(), admission.getSkipReason());
            finish(task, ctx, record, start, admission);
            return record;
        }
        if (source != TaskTriggerSource.SCHEDULE)
        {
            log.info("任务手动触发：{}，runId={}", task.getTaskKey(), ctx.getRunId());
        }
        TaskRunRecord record = new TaskRunRecord();
        record.setStartTime(start);
        try
        {
            handler.run(ctx);
            record.setOutcome(TaskOutcome.SUCCESS);
        }
        catch (Throwable t)
        {
            record.setOutcome(TaskOutcome.FAILED);
            record.setMessage(brief(t));
            log.error("任务执行失败：{}，runId={}", task.getTaskKey(), ctx.getRunId(), t);
        }
        finish(task, ctx, record, start, admission);
        return record;
    }

    /**
     * 统一收尾：超时观察标记 → 退出准入（释放集群锁/运行标记）→ 通知监听落库。
     * 监听各自 try/catch 隔离，一个监听异常不影响其他监听与调度。
     */
    private void finish(ScheduledTask task, TaskExecutionContext ctx, TaskRunRecord record, long start,
            ScheduledTaskCoordinator.Admission admission)
    {
        long end = System.currentTimeMillis();
        record.setEndTime(end);
        record.setDurationMs(end - start);
        long timeout = effectiveTimeout(task);
        if (record.getOutcome() == TaskOutcome.SUCCESS && timeout > 0L && record.getDurationMs() > timeout)
        {
            record.setOutcome(TaskOutcome.TIMEOUT);
            record.setMessage("执行超过超时阈值 " + timeout + "ms（观察态，未中断）");
            log.warn("任务执行超时：{}，耗时 {}ms，阈值 {}ms", task.getTaskKey(), record.getDurationMs(), timeout);
        }
        coordinator.release(task, admission);
        for (ScheduledTaskListener listener : listeners)
        {
            try
            {
                listener.onFinish(task, ctx, record);
            }
            catch (RuntimeException e)
            {
                log.error("任务监听通知失败：{}", listener.getClass().getSimpleName(), e);
            }
        }
    }

    /** 任务级超时优先，未配置回落全局默认 */
    private long effectiveTimeout(ScheduledTask task)
    {
        return task.getTimeoutMs() > 0L ? task.getTimeoutMs() : properties.getDefaultTimeoutMs();
    }

    private Trigger buildTrigger(ScheduledTask task)
    {
        switch (task.getTriggerType())
        {
            case CRON:
                return new CronTrigger(task.getCronExpr());
            case FIXED_RATE:
                PeriodicTrigger rate = new PeriodicTrigger(Duration.ofSeconds(task.getFixedSeconds()));
                rate.setInitialDelay(Duration.ZERO);
                rate.setFixedRate(true);
                return rate;
            case FIXED_DELAY:
                PeriodicTrigger delay = new PeriodicTrigger(Duration.ofSeconds(task.getFixedSeconds()));
                delay.setInitialDelay(Duration.ZERO);
                delay.setFixedRate(false);
                return delay;
            default:
                throw new ServiceException("不支持的触发类型：" + task.getTriggerType());
        }
    }

    private ScheduledTaskHandler resolveHandler(ScheduledTask task)
    {
        ScheduledTaskHandler cached = handlerCache.get(task.getTaskKey());
        if (cached != null)
        {
            return cached;
        }
        try
        {
            ScheduledTaskHandler handler = applicationContext.getBean(task.getHandlerBean(),
                    ScheduledTaskHandler.class);
            handlerCache.put(task.getTaskKey(), handler);
            return handler;
        }
        catch (BeansException e)
        {
            return null;
        }
    }

    private void cancel(String taskKey)
    {
        ScheduledFuture<?> future = futures.remove(taskKey);
        if (future != null)
        {
            future.cancel(false);
        }
    }

    private String brief(Throwable t)
    {
        String msg = t.getMessage();
        String type = t.getClass().getSimpleName();
        return msg == null || msg.isEmpty() ? type : type + ": " + msg;
    }

    @PreDestroy
    public void shutdown()
    {
        futures.clear();
        handlerCache.clear();
        scheduler.shutdown();
        log.info("定时任务调度器已关闭");
    }

    @Override
    public void destroy()
    {
        shutdown();
    }

    /** 当前已调度任务数（监控） */
    public int scheduledCount()
    {
        return futures.size();
    }
}
