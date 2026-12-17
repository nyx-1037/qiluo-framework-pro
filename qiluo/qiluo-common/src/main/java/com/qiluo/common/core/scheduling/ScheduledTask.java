package com.qiluo.common.core.scheduling;

/**
 * 定时任务定义（不可变值对象）：调度器、注册表、管理页共用的唯一任务描述。
 *
 * @author qiluo
 */
public final class ScheduledTask
{
    /** 任务唯一键（管理页 URL / 集群锁键 / 日志聚合键） */
    private final String taskKey;

    /** 任务名称（展示） */
    private final String taskName;

    /** 执行器 Bean 名（Spring 容器中的 {@link ScheduledTaskHandler} 实现） */
    private final String handlerBean;

    /** 触发类型 */
    private final ScheduledTriggerType triggerType;

    /** Cron 表达式（triggerType=CRON） */
    private final String cronExpr;

    /** 固定周期秒数（triggerType=FIXED_RATE / FIXED_DELAY） */
    private final long fixedSeconds;

    /** 并发策略 */
    private final TaskConcurrency concurrency;

    /** 执行域（集群单实例 / 每节点） */
    private final TaskScope scope;

    /** 超时毫秒数；0=不限（仅观察标记，不中断线程） */
    private final long timeoutMs;

    /** 是否启用 */
    private final boolean enabled;

    /** 描述 */
    private final String description;

    private ScheduledTask(Builder builder)
    {
        this.taskKey = builder.taskKey;
        this.taskName = builder.taskName;
        this.handlerBean = builder.handlerBean;
        this.triggerType = builder.triggerType;
        this.cronExpr = builder.cronExpr;
        this.fixedSeconds = builder.fixedSeconds;
        this.concurrency = builder.concurrency;
        this.scope = builder.scope;
        this.timeoutMs = builder.timeoutMs;
        this.enabled = builder.enabled;
        this.description = builder.description;
    }

    public static Builder builder()
    {
        return new Builder();
    }

    public String getTaskKey()
    {
        return taskKey;
    }

    public String getTaskName()
    {
        return taskName;
    }

    public String getHandlerBean()
    {
        return handlerBean;
    }

    public ScheduledTriggerType getTriggerType()
    {
        return triggerType;
    }

    public String getCronExpr()
    {
        return cronExpr;
    }

    public long getFixedSeconds()
    {
        return fixedSeconds;
    }

    public TaskConcurrency getConcurrency()
    {
        return concurrency;
    }

    public TaskScope getScope()
    {
        return scope;
    }

    public long getTimeoutMs()
    {
        return timeoutMs;
    }

    public boolean isEnabled()
    {
        return enabled;
    }

    public String getDescription()
    {
        return description;
    }

    /** 触发描述（管理页展示） */
    public String triggerText()
    {
        if (triggerType == ScheduledTriggerType.CRON)
        {
            return "CRON " + cronExpr;
        }
        return (triggerType == ScheduledTriggerType.FIXED_RATE ? "固定频率 " : "固定延迟 ") + fixedSeconds + "秒";
    }

    public static final class Builder
    {
        private String taskKey;
        private String taskName;
        private String handlerBean;
        private ScheduledTriggerType triggerType = ScheduledTriggerType.CRON;
        private String cronExpr;
        private long fixedSeconds;
        private TaskConcurrency concurrency = TaskConcurrency.SERIAL;
        private TaskScope scope = TaskScope.CLUSTER;
        private long timeoutMs;
        private boolean enabled;
        private String description = "";

        public Builder taskKey(String taskKey)
        {
            this.taskKey = taskKey;
            return this;
        }

        public Builder taskName(String taskName)
        {
            this.taskName = taskName;
            return this;
        }

        public Builder handlerBean(String handlerBean)
        {
            this.handlerBean = handlerBean;
            return this;
        }

        public Builder triggerType(ScheduledTriggerType triggerType)
        {
            this.triggerType = triggerType;
            return this;
        }

        public Builder cronExpr(String cronExpr)
        {
            this.cronExpr = cronExpr;
            return this;
        }

        public Builder fixedSeconds(long fixedSeconds)
        {
            this.fixedSeconds = fixedSeconds;
            return this;
        }

        public Builder concurrency(TaskConcurrency concurrency)
        {
            this.concurrency = concurrency;
            return this;
        }

        public Builder scope(TaskScope scope)
        {
            this.scope = scope;
            return this;
        }

        public Builder timeoutMs(long timeoutMs)
        {
            this.timeoutMs = timeoutMs;
            return this;
        }

        public Builder enabled(boolean enabled)
        {
            this.enabled = enabled;
            return this;
        }

        public Builder description(String description)
        {
            this.description = description;
            return this;
        }

        public ScheduledTask build()
        {
            if (taskKey == null || taskKey.isEmpty())
            {
                throw new IllegalArgumentException("任务键 taskKey 不能为空");
            }
            if (handlerBean == null || handlerBean.isEmpty())
            {
                throw new IllegalArgumentException("任务执行器 handlerBean 不能为空：" + taskKey);
            }
            if (triggerType == ScheduledTriggerType.CRON && (cronExpr == null || cronExpr.isEmpty()))
            {
                throw new IllegalArgumentException("CRON 任务必须配置 cronExpr：" + taskKey);
            }
            if (triggerType != ScheduledTriggerType.CRON && fixedSeconds <= 0L)
            {
                throw new IllegalArgumentException("FIXED 任务必须配置 fixedSeconds > 0：" + taskKey);
            }
            return new ScheduledTask(this);
        }
    }
}
