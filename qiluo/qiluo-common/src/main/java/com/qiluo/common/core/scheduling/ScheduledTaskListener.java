package com.qiluo.common.core.scheduling;

/**
 * 任务执行监听 SPI：每次执行（含跳过）结束均可观测，system 层实现负责落库（sys_scheduled_task_log）。
 *
 * 约定：onFinish 内不得再抛异常阻断调度循环（实现方自行兜底）。
 *
 * @author qiluo
 */
public interface ScheduledTaskListener
{
    /**
     * 执行结束（含跳过，outcome=SKIPPED）
     *
     * @param record 执行记录（状态/耗时/信息）
     */
    void onFinish(ScheduledTask task, TaskExecutionContext ctx, TaskRunRecord record);
}
