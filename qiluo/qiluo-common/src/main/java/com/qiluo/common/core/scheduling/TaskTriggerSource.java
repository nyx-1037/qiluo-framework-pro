package com.qiluo.common.core.scheduling;

/**
 * 触发来源
 *
 * @author qiluo
 */
public enum TaskTriggerSource
{
    /** 调度器定时触发 */
    SCHEDULE,

    /** 管理页手动执行 */
    MANUAL,

    /** 启动补偿（上次停机错过且配置允许补偿时触发，预留） */
    STARTUP
}
