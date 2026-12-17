package com.qiluo.common.core.lock;

/**
 * 锁操作异常：获取锁失败（含等待超时）、锁存储（Redis）不可用、持锁执行业务异常
 *
 * 继承运行时异常，避免污染模板方法签名；fail-fast 语义，不在异常路径降级为无锁执行，
 * 防止并发关键区在多节点/Redis 抖动时失去互斥。
 *
 * @author qiluo
 */
public class LockException extends RuntimeException
{
    private static final long serialVersionUID = 1L;

    public LockException(String message)
    {
        super(message);
    }

    public LockException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
