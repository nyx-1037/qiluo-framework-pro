package com.qiluo.system.domain;

import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.qiluo.common.core.domain.BaseEntity;

/**
 * 定时任务执行日志对象 sys_scheduled_task_log
 *
 * 每次触发（含跳过）一条：runId 贯穿链路，nodeId 标记执行节点，
 * 用于回答「这次任务谁在什么时候跑的、结果如何」。本表由调度引擎监听 SPI 自动写入。
 *
 * @author qiluo
 */
public class SysScheduledTaskLog extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 日志ID */
    private Long logId;

    /** 任务ID */
    private Long taskId;

    /** 任务键（快照，任务删除后历史可读） */
    private String taskKey;

    /** 任务名称（快照） */
    private String taskName;

    /** 执行节点标识 */
    private String nodeId;

    /** 本次执行 ID */
    private String runId;

    /** 触发来源（SCHEDULE/MANUAL/STARTUP） */
    private String triggerSource;

    /** 触发时刻 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date fireTime;

    /** 结束时刻 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date endTime;

    /** 耗时毫秒 */
    private Long durationMs;

    /** 执行结果（SUCCESS/FAILED/TIMEOUT/SKIPPED） */
    private String outcome;

    /** 跳过原因（RUNNING/CLUSTER_BUSY/LOCK_FAIL/DISABLED/NO_HANDLER） */
    private String skipCode;

    /** 执行信息（异常摘要 / 跳过说明） */
    private String msg;

    /** 记录时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date logTime;

    public Long getLogId()
    {
        return logId;
    }

    public void setLogId(Long logId)
    {
        this.logId = logId;
    }

    public Long getTaskId()
    {
        return taskId;
    }

    public void setTaskId(Long taskId)
    {
        this.taskId = taskId;
    }

    public String getTaskKey()
    {
        return taskKey;
    }

    public void setTaskKey(String taskKey)
    {
        this.taskKey = taskKey;
    }

    public String getTaskName()
    {
        return taskName;
    }

    public void setTaskName(String taskName)
    {
        this.taskName = taskName;
    }

    public String getNodeId()
    {
        return nodeId;
    }

    public void setNodeId(String nodeId)
    {
        this.nodeId = nodeId;
    }

    public String getRunId()
    {
        return runId;
    }

    public void setRunId(String runId)
    {
        this.runId = runId;
    }

    public String getTriggerSource()
    {
        return triggerSource;
    }

    public void setTriggerSource(String triggerSource)
    {
        this.triggerSource = triggerSource;
    }

    public Date getFireTime()
    {
        return fireTime;
    }

    public void setFireTime(Date fireTime)
    {
        this.fireTime = fireTime;
    }

    public Date getEndTime()
    {
        return endTime;
    }

    public void setEndTime(Date endTime)
    {
        this.endTime = endTime;
    }

    public Long getDurationMs()
    {
        return durationMs;
    }

    public void setDurationMs(Long durationMs)
    {
        this.durationMs = durationMs;
    }

    public String getOutcome()
    {
        return outcome;
    }

    public void setOutcome(String outcome)
    {
        this.outcome = outcome;
    }

    public String getSkipCode()
    {
        return skipCode;
    }

    public void setSkipCode(String skipCode)
    {
        this.skipCode = skipCode;
    }

    public String getMsg()
    {
        return msg;
    }

    public void setMsg(String msg)
    {
        this.msg = msg;
    }

    public Date getLogTime()
    {
        return logTime;
    }

    public void setLogTime(Date logTime)
    {
        this.logTime = logTime;
    }
}
