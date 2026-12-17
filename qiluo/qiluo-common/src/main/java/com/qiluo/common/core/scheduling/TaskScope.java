package com.qiluo.common.core.scheduling;

/**
 * 任务执行域（集群语义）
 *
 * @author qiluo
 */
public enum TaskScope
{
    /**
     * 集群单实例：凭分布式锁竞争执行权，同一时刻整个集群只有一个节点在跑
     * （分布式报表聚合、全量同步等必须全局互斥的作业）。
     */
    CLUSTER,

    /**
     * 每节点执行：不做集群互斥，所有节点各自执行（本地缓存预热、节点本地巡检）。
     */
    INSTANCE
}
