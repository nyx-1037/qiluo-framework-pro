package com.qiluo.common.core.scheduling;

/**
 * 跳过原因（仅 outcome=SKIPPED 时有值）
 *
 * @author qiluo
 */
public enum TaskSkipCode
{
    /** 节点内上一次执行未结束，串行策略跳过本次 */
    RUNNING,

    /** 其他节点持有集群锁，本节点跳过 */
    CLUSTER_BUSY,

    /** 锁存储不可用且策略为 SKIP，跳过以避免集群重复执行 */
    LOCK_FAIL,

    /** 任务已停用（手动触发停用任务时） */
    DISABLED,

    /** handler Bean 不存在（配置错误，永不调度，防止静默失效） */
    NO_HANDLER
}
