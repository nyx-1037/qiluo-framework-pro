package com.qiluo.common.core.scheduling;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 调度引擎配置（application.yml：{@code qiluo.scheduling.*}）
 *
 * @author qiluo
 */
@Component
@ConfigurationProperties(prefix = "qiluo.scheduling")
public class SchedulingProperties
{
    /** 引擎总开关（false = 本节点不调度任何任务，可作纯备用节点） */
    private boolean enabled = true;

    /** 调度线程池大小（并发任务并行度） */
    private int poolSize = 8;

    /** 默认超时毫秒数（0=不限；仅观察标记不中断，单任务超时以任务定义覆盖） */
    private long defaultTimeoutMs = 0L;

    /** 集群锁不可用时的降级策略：SKIP=跳过本次执行（默认，保全局不重复）；RUN=无互斥执行（保本地执行） */
    private String lockFailStrategy = "SKIP";

    /** 手动触发时同步等待执行结果的最大秒数 */
    private long manualWaitSeconds = 60L;

    public boolean isEnabled()
    {
        return enabled;
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    public int getPoolSize()
    {
        return poolSize;
    }

    public void setPoolSize(int poolSize)
    {
        this.poolSize = Math.max(1, poolSize);
    }

    public long getDefaultTimeoutMs()
    {
        return defaultTimeoutMs;
    }

    public void setDefaultTimeoutMs(long defaultTimeoutMs)
    {
        this.defaultTimeoutMs = Math.max(0L, defaultTimeoutMs);
    }

    public String getLockFailStrategy()
    {
        return lockFailStrategy;
    }

    public void setLockFailStrategy(String lockFailStrategy)
    {
        this.lockFailStrategy = lockFailStrategy;
    }

    public long getManualWaitSeconds()
    {
        return manualWaitSeconds;
    }

    public void setManualWaitSeconds(long manualWaitSeconds)
    {
        this.manualWaitSeconds = Math.max(1L, manualWaitSeconds);
    }
}
