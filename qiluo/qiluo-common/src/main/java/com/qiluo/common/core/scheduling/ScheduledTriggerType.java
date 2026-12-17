package com.qiluo.common.core.scheduling;

/**
 * 任务触发类型
 *
 * @author qiluo
 */
public enum ScheduledTriggerType
{
    /** Cron 表达式（Spring 6 位：秒 分 时 日 月 周） */
    CRON,

    /** 固定频率（毫秒级触发间隔，上一次触发延误会紧凑补跑，适合准点心跳类） */
    FIXED_RATE,

    /** 固定延迟（上一次执行结束后再等待固定秒数，天然不叠加，适合自续型轮询） */
    FIXED_DELAY
}
