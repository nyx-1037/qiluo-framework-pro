package com.qiluo.common.core.lock;

import java.util.concurrent.TimeUnit;

/**
 * 通用并发锁模板：屏蔽底层存储（Redis 分布式 / JVM 本地），对业务只暴露
 * 「加锁执行」与「尝试加锁」原语，加锁/解锁逻辑（重入、等待、租约、看门狗续期）全部收敛在本模板。
 *
 * 使用方式：
 * <pre>
 *   // 模板方法（推荐）：自动释放
 *   lockTemplate.execute("qiluo:lock:order:" + orderId, 3000L, 30000L, () -&gt; {
 *       // 持锁业务
 *       return null;
 *   });
 *   // 手动控制：跨方法持锁
 *   LockKey key = lockTemplate.tryAcquire(name, 0L, 30000L);
 *   if (key == null) { throw new LockException("锁被占用"); }
 *   try { ... } finally { lockTemplate.release(key); }
 * </pre>
 *
 * 租约语义：leaseTimeMs &gt; 0 为固定租约（毫秒，到点自动释放，防持锁进程宕机造成死锁）；
 * leaseTimeMs &lt; 0 表示启用看门狗续期，实际租约为其绝对值、周期性续期（适合执行时长不可预估的业务）。
 *
 * @author qiluo
 */
public interface LockTemplate
{
    /** 默认最大等待时间（毫秒）：0 = 只尝试一次 */
    long DEFAULT_WAIT_MS = 0L;

    /** 默认固定租约（毫秒） */
    long DEFAULT_LEASE_MS = 30_000L;

    /**
     * 尝试获取锁（支持等待：等待期内自旋重试，失败返回 null 而不抛异常）
     *
     * @param name       完整存储键名（调用方保证全局唯一，建议含业务域与业务 ID）
     * @param waitTimeMs 最大等待毫秒数；0 = 尝试一次即返回
     * @param leaseTimeMs 租约毫秒数；>0 固定租约，<0 看门狗续期（租约为绝对值）
     * @return 锁句柄；获取失败返回 null
     * @throws LockException 锁存储不可用（fail-fast，不降级为无锁）
     */
    LockKey tryAcquire(String name, long waitTimeMs, long leaseTimeMs);

    /**
     * 释放锁（幂等；只释放本调用方持有的锁，值不匹配时静默忽略）
     *
     * @param lockKey tryAcquire 返回的句柄
     * @return 是否真正执行了释放
     */
    boolean release(LockKey lockKey);

    /**
     * 当前线程是否持有该锁（重入保护依赖此判断）
     */
    boolean isHeldByCurrentThread(String name);

    /**
     * 模板方法：加锁执行业务，结束（含异常）自动释放
     *
     * @throws LockException 获取锁失败或锁存储不可用
     */
    <T> T execute(String name, long waitTimeMs, long leaseTimeMs, LockExecutor<T> executor);

    /**
     * 模板方法：默认 0 等待 + 30 秒固定租约
     */
    <T> T execute(String name, LockExecutor<T> executor);

    /**
     * 当前模板是否支持分布式互斥（Redis 为 true，本地模板为 false）
     */
    boolean isDistributed();

    /**
     * 当前模板类型名（日志 / 监控展示用）
     */
    String getType();

    /**
     * 毫秒单位重载
     */
    default LockKey tryAcquire(String name, long waitTime, long leaseTime, TimeUnit unit)
    {
        return tryAcquire(name, unit.toMillis(waitTime), unit.toMillis(leaseTime));
    }
}
