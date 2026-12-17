package com.qiluo.common.core.scheduling;

/**
 * 任务执行结果状态
 *
 * @author qiluo
 */
public enum TaskOutcome
{
    /** 执行成功 */
    SUCCESS,

    /** 执行抛异常（含业务异常与 handler 未找到等配置错误） */
    FAILED,

    /** 执行超时（观察态标记，不中断业务线程；详见 {@link TaskRunRecord#getOutcome()}） */
    TIMEOUT,

    /** 本次触发未执行（跳过；原因见 {@link TaskSkipCode}） */
    SKIPPED
}
