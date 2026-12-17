package com.qiluo.common.core.scheduling;

import java.util.UUID;

/**
 * 单次执行上下文：runId 贯穿日志与链路，便于把执行记录、异常堆栈与具体触发关联。
 *
 * @author qiluo
 */
public class TaskExecutionContext
{
    /** 任务键 */
    private final String taskKey;

    /** 本次执行 ID（一次触发一条，手动/定时均唯一） */
    private final String runId;

    /** 触发来源 */
    private final TaskTriggerSource triggerSource;

    /** 触发时刻（调度器决定触发的系统时间） */
    private final long fireTime;

    public TaskExecutionContext(String taskKey, TaskTriggerSource triggerSource, long fireTime)
    {
        this.taskKey = taskKey;
        this.runId = UUID.randomUUID().toString().replace("-", "");
        this.triggerSource = triggerSource;
        this.fireTime = fireTime;
    }

    public String getTaskKey()
    {
        return taskKey;
    }

    public String getRunId()
    {
        return runId;
    }

    public TaskTriggerSource getTriggerSource()
    {
        return triggerSource;
    }

    public long getFireTime()
    {
        return fireTime;
    }

    public boolean isManual()
    {
        return triggerSource == TaskTriggerSource.MANUAL;
    }
}
