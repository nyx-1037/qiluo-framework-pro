package com.qiluo.common.core.scheduling;

/**
 * 单次执行记录（监听 SPI 的观察对象，system 层负责持久化）
 *
 * @author qiluo
 */
public class TaskRunRecord
{
    /** 结果状态 */
    private TaskOutcome outcome = TaskOutcome.SUCCESS;

    /** 跳过原因（outcome=SKIPPED） */
    private TaskSkipCode skipCode;

    /** 执行信息（异常摘要 / 跳过说明） */
    private String message = "";

    /** 实际开始时间（毫秒时间戳；SKIPPED 时为 0） */
    private long startTime;

    /** 结束时间（毫秒时间戳） */
    private long endTime;

    /** 耗时毫秒 */
    private long durationMs;

    public static TaskRunRecord skipped(TaskSkipCode skipCode, String message)
    {
        TaskRunRecord record = new TaskRunRecord();
        record.outcome = TaskOutcome.SKIPPED;
        record.skipCode = skipCode;
        record.message = message;
        record.endTime = System.currentTimeMillis();
        return record;
    }

    public static TaskRunRecord failed(String message)
    {
        TaskRunRecord record = new TaskRunRecord();
        record.outcome = TaskOutcome.FAILED;
        record.message = message;
        return record;
    }

    public TaskOutcome getOutcome()
    {
        return outcome;
    }

    public void setOutcome(TaskOutcome outcome)
    {
        this.outcome = outcome;
    }

    public TaskSkipCode getSkipCode()
    {
        return skipCode;
    }

    public void setSkipCode(TaskSkipCode skipCode)
    {
        this.skipCode = skipCode;
    }

    public String getMessage()
    {
        return message;
    }

    public void setMessage(String message)
    {
        this.message = message;
    }

    public long getStartTime()
    {
        return startTime;
    }

    public void setStartTime(long startTime)
    {
        this.startTime = startTime;
    }

    public long getEndTime()
    {
        return endTime;
    }

    public void setEndTime(long endTime)
    {
        this.endTime = endTime;
    }

    public long getDurationMs()
    {
        return durationMs;
    }

    public void setDurationMs(long durationMs)
    {
        this.durationMs = durationMs;
    }
}
