package com.qiluo.common.core.lock;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 锁模板基类：统一实现「模板方法执行」与「线程重入」（同线程嵌套持同一把锁只加一层引用计数，
 * 避免 Redis 重入自锁与本地锁计数错乱）。
 *
 * 子类只需实现 tryAcquire / release / isHeldByCurrentThread 的底层存储细节。
 *
 * @author qiluo
 */
public abstract class AbstractLockTemplate implements LockTemplate
{
    /** 每次获取失败后的自旋间隔（毫秒） */
    protected static final long RETRY_INTERVAL_MS = 20L;

    /** 当前线程持有的锁（name -> 重入状态） */
    private final ThreadLocal<Map<String, ReentrantState>> holders = ThreadLocal.withInitial(HashMap::new);

    @Override
    public <T> T execute(String name, long waitTimeMs, long leaseTimeMs, LockExecutor<T> executor)
    {
        if (waitTimeMs < 0L || leaseTimeMs == 0L)
        {
            throw new LockException("锁参数非法：waitTimeMs=" + waitTimeMs + "，leaseTimeMs=" + leaseTimeMs);
        }
        ReentrantState state = holders.get().get(name);
        if (state != null)
        {
            // 同线程重入：不再触碰底层存储，退出时由最外层统一释放
            state.count++;
            try
            {
                return run(executor);
            }
            finally
            {
                state.count--;
            }
        }
        LockKey lockKey = tryAcquire(name, waitTimeMs, leaseTimeMs);
        if (lockKey == null)
        {
            throw new LockException("获取锁失败（等待 " + waitTimeMs + "ms 后仍被占用）：" + name);
        }
        ReentrantState holder = new ReentrantState(lockKey, 1);
        holders.get().put(name, holder);
        try
        {
            return run(executor);
        }
        finally
        {
            holders.get().remove(name);
            release(lockKey);
        }
    }

    @Override
    public <T> T execute(String name, LockExecutor<T> executor)
    {
        return execute(name, DEFAULT_WAIT_MS, DEFAULT_LEASE_MS, executor);
    }

    /**
     * 执行业务：运行时异常与 Error 原样透传（不包装成 LockException，保留业务语义），
     * 受检异常包装为 LockException 抛出。
     */
    private <T> T run(LockExecutor<T> executor)
    {
        try
        {
            return executor.execute();
        }
        catch (RuntimeException | Error e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new LockException("持锁业务执行异常", e);
        }
    }

    /** 生成持有者标识（UUID，无横线紧凑形式） */
    protected String newOwnerValue()
    {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 当前线程是否正持有该锁（重入判断的唯一事实源，各存储实现复用）
     */
    protected final boolean currentThreadHolds(String name)
    {
        return holders.get().containsKey(name);
    }

    /**
     * 重入状态：本线程对同一把锁的持有句柄与引用计数
     */
    protected static final class ReentrantState
    {
        final LockKey lockKey;
        int count;

        ReentrantState(LockKey lockKey, int count)
        {
            this.lockKey = lockKey;
            this.count = count;
        }
    }
}
