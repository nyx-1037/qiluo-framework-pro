package com.qiluo.common.core.lock;

/**
 * 加锁执行业务回调（模板方法模式：加锁/解锁对业务透明）
 *
 * @author qiluo
 */
@FunctionalInterface
public interface LockExecutor<T>
{
    /**
     * 持锁状态下执行业务逻辑
     *
     * @return 业务返回值（无返回可用 {@code Void} 并返回 null）
     * @throws Exception 业务异常原样抛出（运行时异常与 Error 不被包装）
     */
    T execute() throws Exception;
}
