package com.qiluo.common.core.lock;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 本地（JVM 进程内）锁模板：单节点部署或本地临界区互斥使用，零外部依赖、零网络开销。
 *
 * 多节点部署互斥请使用 {@link RedisLockTemplate}（分布式）。本实现采用
 *「锁单元 + 引用计数」结构：锁不再被持有时自动从注册表移除，避免键累积。
 *
 * @author qiluo
 */
public class LocalLockTemplate extends AbstractLockTemplate
{
    /** name -> 锁单元 */
    private final ConcurrentHashMap<String, LockCell> cells = new ConcurrentHashMap<>();

    @Override
    public LockKey tryAcquire(String name, long waitTimeMs, long leaseTimeMs)
    {
        requireLease(name, leaseTimeMs);
        LockCell cell = cells.compute(name, (k, v) ->
        {
            if (v == null)
            {
                v = new LockCell();
            }
            v.refs++;
            return v;
        });
        boolean locked;
        try
        {
            locked = waitTimeMs <= 0L ? cell.lock.tryLock() : cell.lock.tryLock(waitTimeMs, TimeUnit.MILLISECONDS);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            dropRef(name);
            throw new LockException("等待锁被中断：" + name, e);
        }
        if (!locked)
        {
            dropRef(name);
            return null;
        }
        return new LockKey(name, newOwnerValue());
    }

    @Override
    public boolean release(LockKey lockKey)
    {
        if (lockKey == null)
        {
            return false;
        }
        LockCell cell = cells.get(lockKey.getName());
        if (cell == null || !cell.lock.isHeldByCurrentThread())
        {
            return false;
        }
        cell.lock.unlock();
        dropRef(lockKey.getName());
        return true;
    }

    @Override
    public boolean isHeldByCurrentThread(String name)
    {
        LockCell cell = cells.get(name);
        return cell != null && cell.lock.isHeldByCurrentThread();
    }

    @Override
    public boolean isDistributed()
    {
        return false;
    }

    @Override
    public String getType()
    {
        return "local";
    }

    /** 引用计数 -1，归零后移除锁单元（compute 原子完成，防止与并发获取竞态） */
    private void dropRef(String name)
    {
        cells.computeIfPresent(name, (k, v) ->
        {
            v.refs--;
            return v.refs <= 0 ? null : v;
        });
    }

    /**
     * 锁单元：ReentrantLock 提供线程级互斥与重入，refs 记录注册引用防止过早清理
     */
    private static final class LockCell
    {
        final ReentrantLock lock = new ReentrantLock();
        int refs;
    }

    static void requireLease(String name, long leaseTimeMs)
    {
        if (leaseTimeMs == 0L)
        {
            throw new LockException("锁租约不能为 0：" + name);
        }
        if (leaseTimeMs < 0L)
        {
            throw new LockException("本地锁不支持看门狗续期（leaseTime 需 > 0）：" + name);
        }
    }
}
