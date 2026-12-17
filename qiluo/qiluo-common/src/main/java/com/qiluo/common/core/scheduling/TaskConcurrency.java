package com.qiluo.common.core.scheduling;

/**
 * 任务并发策略（单节点内语义）
 *
 * @author qiluo
 */
public enum TaskConcurrency
{
    /**
     * 串行：上一次未结束时，本次触发整体跳过（记录 SKIPPED_RUNNING）。
     * 适合报表统计、数据同步等必须顺序执行的作业。
     */
    SERIAL,

    /**
     * 并行：允许同一任务多次并发执行（由线程池容量兜底）。
     * 适合彼此无状态依赖的推送/清理型作业。
     */
    PARALLEL
}
