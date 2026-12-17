package com.qiluo.common.core.scheduling;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 定时任务注册表：全系统任务定义的唯一注册处（并发安全）。
 *
 * 任务来源有两种，均经本表入册，调度器只认本表：
 * <ul>
 * <li>数据库任务（{@code sys_scheduled_task}，管理页可增删改启停）；</li>
 * <li>程序化任务（业务模块在启动期直接 {@link #register}，随代码发布，如内置作业）。</li>
 * </ul>
 * 注册/更新/注销会同步通知 {@link TaskRegistryListener}（调度器据此重建触发器）。
 *
 * @author qiluo
 */
@Component
public class ScheduledTaskRegistry
{
    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskRegistry.class);

    private final Map<String, ScheduledTask> tasks = new ConcurrentHashMap<>();

    private TaskRegistryListener listener;

    @Autowired(required = false)
    public void setListener(TaskRegistryListener listener)
    {
        this.listener = listener;
    }

    /**
     * 注册或更新任务（同键覆盖；调度器据此重建触发器）
     */
    public void register(ScheduledTask task)
    {
        ScheduledTask old = tasks.put(task.getTaskKey(), task);
        log.info("定时任务注册：{}（{}，{}，{}）", task.getTaskKey(), task.triggerText(),
                task.getConcurrency(), task.getScope());
        if (listener != null)
        {
            listener.onTaskChanged(task);
        }
    }

    /**
     * 注销任务（取消调度并移除定义）
     */
    public void unregister(String taskKey)
    {
        ScheduledTask removed = tasks.remove(taskKey);
        if (removed != null && listener != null)
        {
            listener.onTaskRemoved(taskKey);
        }
    }

    public ScheduledTask get(String taskKey)
    {
        return tasks.get(taskKey);
    }

    public boolean contains(String taskKey)
    {
        return tasks.containsKey(taskKey);
    }

    public List<ScheduledTask> list()
    {
        return List.copyOf(tasks.values());
    }

    /**
     * 定义变化通知（调度器实现：重建/取消对应触发器）
     */
    public interface TaskRegistryListener
    {
        void onTaskChanged(ScheduledTask task);

        void onTaskRemoved(String taskKey);
    }
}
