package com.qiluo.common.core.scheduling;

/**
 * 任务执行器：业务模块实现本接口并注册为 Spring Bean，
 * 再在任务定义中通过 bean 名引用，即完成接入——调度、并发控制、集群互斥、日志全由框架承担。
 *
 * @author qiluo
 */
@FunctionalInterface
public interface ScheduledTaskHandler
{
    /**
     * 执行业务（在调度线程池内被调用，异常由框架捕获记录，不影响其他任务）
     *
     * @param context 本次执行上下文（任务键 / runId / 触发来源 / 触发时刻）
     */
    void run(TaskExecutionContext context) throws Exception;
}
