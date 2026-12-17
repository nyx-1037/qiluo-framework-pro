package com.qiluo.system.domain;

import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.qiluo.common.core.domain.BaseEntity;

/**
 * 定时任务对象 sys_scheduled_task
 *
 * 定义与执行分离：本表只描述「何时触发、怎么执行、由谁执行」，
 * 调度/并发/集群互斥由调度引擎承担（{@code com.qiluo.common.core.scheduling}）。
 *
 * @author qiluo
 */
public class SysScheduledTask extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 任务ID */
    private Long taskId;

    /** 任务键（唯一） */
    private String taskKey;

    /** 任务名称 */
    private String taskName;

    /** 执行器 Bean 名（ScheduledTaskHandler 实现） */
    private String handlerBean;

    /** 触发类型（CRON/FIXED_RATE/FIXED_DELAY） */
    private String triggerType;

    /** Cron 表达式 */
    private String cronExpr;

    /** 固定周期（秒） */
    private Long fixedSeconds;

    /** 并发策略（SERIAL/PARALLEL） */
    private String concurrency;

    /** 执行域（CLUSTER/INSTANCE） */
    private String scope;

    /** 超时毫秒数（0=不限） */
    private Long timeoutMs;

    /** 状态（0启用 1停用） */
    private String enabled;

    /** 累计执行次数（成功/失败/跳过均计入） */
    private Long runCount;

    /** 最近一次执行时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastRunTime;

    /** 最近一次执行结果（SUCCESS/FAILED/TIMEOUT/SKIPPED） */
    private String lastResult;

    /** 备注 */
    private String remark;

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

    public String getHandlerBean()
    {
        return handlerBean;
    }

    public void setHandlerBean(String handlerBean)
    {
        this.handlerBean = handlerBean;
    }

    public String getTriggerType()
    {
        return triggerType;
    }

    public void setTriggerType(String triggerType)
    {
        this.triggerType = triggerType;
    }

    public String getCronExpr()
    {
        return cronExpr;
    }

    public void setCronExpr(String cronExpr)
    {
        this.cronExpr = cronExpr;
    }

    public Long getFixedSeconds()
    {
        return fixedSeconds;
    }

    public void setFixedSeconds(Long fixedSeconds)
    {
        this.fixedSeconds = fixedSeconds;
    }

    public String getConcurrency()
    {
        return concurrency;
    }

    public void setConcurrency(String concurrency)
    {
        this.concurrency = concurrency;
    }

    public String getScope()
    {
        return scope;
    }

    public void setScope(String scope)
    {
        this.scope = scope;
    }

    public Long getTimeoutMs()
    {
        return timeoutMs;
    }

    public void setTimeoutMs(Long timeoutMs)
    {
        this.timeoutMs = timeoutMs;
    }

    public String getEnabled()
    {
        return enabled;
    }

    public void setEnabled(String enabled)
    {
        this.enabled = enabled;
    }

    public Long getRunCount()
    {
        return runCount;
    }

    public void setRunCount(Long runCount)
    {
        this.runCount = runCount;
    }

    public Date getLastRunTime()
    {
        return lastRunTime;
    }

    public void setLastRunTime(Date lastRunTime)
    {
        this.lastRunTime = lastRunTime;
    }

    public String getLastResult()
    {
        return lastResult;
    }

    public void setLastResult(String lastResult)
    {
        this.lastResult = lastResult;
    }

    public String getRemark()
    {
        return remark;
    }

    public void setRemark(String remark)
    {
        this.remark = remark;
    }
}
