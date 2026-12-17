package com.qiluo.system.job;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import com.qiluo.common.core.scheduling.ScheduledTask;
import com.qiluo.common.core.scheduling.ScheduledTaskRegistry;
import com.qiluo.common.core.scheduling.ScheduledTriggerType;
import com.qiluo.common.core.scheduling.TaskConcurrency;
import com.qiluo.common.core.scheduling.TaskScope;
import com.qiluo.system.domain.SysScheduledTask;
import com.qiluo.system.service.ISysScheduledTaskService;

/**
 * 定时任务启动装载：应用就绪后把 sys_scheduled_task 中的任务定义注册进调度引擎。
 *
 * 只注册库内任务；代码级（程序化）任务由各模块自行向注册表注册，不受此处影响。
 * 注册是幂等的：同一节点重启后按最新库记录重建触发器；停机期间被删除的任务
 * 因注册表是进程内状态，本次启动自然不会出现，无需额外清理。
 *
 * @author qiluo
 */
@Component
public class ScheduledTaskBootstrap implements ApplicationRunner
{
    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskBootstrap.class);

    @Autowired
    private ISysScheduledTaskService taskService;

    @Autowired
    private ScheduledTaskRegistry taskRegistry;

    @Override
    public void run(ApplicationArguments args)
    {
        List<SysScheduledTask> tasks = taskService.selectTaskList(new SysScheduledTask());
        int registered = 0;
        for (SysScheduledTask task : tasks)
        {
            try
            {
                taskRegistry.register(toEngineTask(task));
                registered++;
            }
            catch (RuntimeException e)
            {
                log.error("任务注册失败（引擎将拒绝调度该任务）：{}，{}", task.getTaskKey(), e.getMessage());
            }
        }
        log.info("定时任务启动装载完成：库内任务 {} 个，注册成功 {} 个", tasks.size(), registered);
    }

    /**
     * 库记录 → 引擎任务定义（枚举值非法时直接抛出，由调用方记录后跳过：
     * 该配置错误的任务不入册、不执行，管理页改对配置保存后即时入册）
     */
    private ScheduledTask toEngineTask(SysScheduledTask task)
    {
        return ScheduledTask.builder()
                .taskKey(task.getTaskKey())
                .taskName(task.getTaskName())
                .handlerBean(task.getHandlerBean())
                .triggerType(ScheduledTriggerType.valueOf(task.getTriggerType()))
                .cronExpr(task.getCronExpr())
                .fixedSeconds(task.getFixedSeconds() == null ? 0L : task.getFixedSeconds())
                .concurrency(TaskConcurrency.valueOf(task.getConcurrency()))
                .scope(TaskScope.valueOf(task.getScope()))
                .timeoutMs(task.getTimeoutMs() == null ? 0L : task.getTimeoutMs())
                .enabled("0".equals(task.getEnabled()))
                .description(task.getRemark())
                .build();
    }
}
