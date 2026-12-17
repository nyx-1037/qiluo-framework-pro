package com.qiluo.common.core.lock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * Redis 分布式锁模板（多节点互斥的事实标准实现）：
 *
 * <ul>
 * <li><b>加锁</b>：{@code SET key uuid NX PX lease} 一步完成占位与租约，无竞态窗口；</li>
 * <li><b>释放</b>：Lua 校验值匹配后才删除，杜绝「误删他人锁 / 锁过期后删新锁」；</li>
 * <li><b>续期</b>：看门狗线程周期性续约（leaseTime &lt; 0 启用），业务执行时长超过固定租约也不会丢锁；</li>
 * <li><b>可用性</b>：Redis 故障 fail-fast 抛 {@link LockException}，绝不静默降级为无锁执行。</li>
 * </ul>
 *
 * 非重入语义：同一线程嵌套持同一把锁走模板基类重入计数，不会再次触碰 Redis。
 *
 * @author qiluo
 */
public class RedisLockTemplate extends AbstractLockTemplate
{
    private static final Logger log = LoggerFactory.getLogger(RedisLockTemplate.class);

    /** 看门狗巡检周期（毫秒） */
    private static final long WATCHDOG_PERIOD_MS = 3_000L;

    private final RedisTemplate<Object, Object> redisTemplate;

    private final RedisScript<Long> releaseScript;

    private final RedisScript<Long> renewScript;

    /** 看门狗续期条目：fullKey -> 续期信息 */
    private final Map<String, RenewEntry> renewEntries = new ConcurrentHashMap<>();

    /** 看门狗调度器（单线程守护线程） */
    private final ScheduledExecutorService watchdog;

    public RedisLockTemplate(RedisTemplate<Object, Object> redisTemplate, RedisScript<Long> releaseScript,
            RedisScript<Long> renewScript)
    {
        this.redisTemplate = redisTemplate;
        this.releaseScript = releaseScript;
        this.renewScript = renewScript;
        this.watchdog = Executors.newSingleThreadScheduledExecutor(r ->
        {
            Thread t = new Thread(r, "lock-watchdog");
            t.setDaemon(true);
            return t;
        });
        this.watchdog.scheduleWithFixedDelay(this::renewHeldLocks, WATCHDOG_PERIOD_MS, WATCHDOG_PERIOD_MS,
                TimeUnit.MILLISECONDS);
    }

    @Override
    public LockKey tryAcquire(String name, long waitTimeMs, long leaseTimeMs)
    {
        requireLease(name, leaseTimeMs);
        String value = newOwnerValue();
        boolean watchdogMode = leaseTimeMs < 0L;
        long leaseMs = watchdogMode ? -leaseTimeMs : leaseTimeMs;
        long deadline = System.currentTimeMillis() + Math.max(waitTimeMs, 0L);
        try
        {
            while (true)
            {
                Boolean acquired = redisTemplate.opsForValue().setIfAbsent(name, value, leaseMs, TimeUnit.MILLISECONDS);
                if (Boolean.TRUE.equals(acquired))
                {
                    if (watchdogMode)
                    {
                        renewEntries.put(name, new RenewEntry(value, leaseMs));
                    }
                    return new LockKey(name, value);
                }
                if (System.currentTimeMillis() >= deadline)
                {
                    return null;
                }
                Thread.sleep(RETRY_INTERVAL_MS);
            }
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new LockException("等待锁被中断：" + name, e);
        }
        catch (RuntimeException e)
        {
            throw new LockException("锁存储不可用（获取失败）：" + name + "，" + e.getMessage(), e);
        }
    }

    @Override
    public boolean release(LockKey lockKey)
    {
        if (lockKey == null)
        {
            return false;
        }
        try
        {
            // 先移除续期登记，防止续约与释放竞态把锁"续回来"
            renewEntries.remove(lockKey.getName());
            Long removed = redisTemplate.execute(releaseScript, List.of(lockKey.getName()), lockKey.getValue());
            return removed != null && removed > 0L;
        }
        catch (RuntimeException e)
        {
            throw new LockException("锁存储不可用（释放失败）：" + lockKey.getName() + "，" + e.getMessage(), e);
        }
    }

    @Override
    public boolean isHeldByCurrentThread(String name)
    {
        return currentThreadHolds(name);
    }

    @Override
    public boolean isDistributed()
    {
        return true;
    }

    @Override
    public String getType()
    {
        return "redis";
    }

    /**
     * 看门狗巡检：对所有续期登记中的锁执行续约（Lua 校验值匹配）；
     * 键已消失（租约到期/被外部删除）则撤销登记，不再无效续约。
     */
    private void renewHeldLocks()
    {
        if (renewEntries.isEmpty())
        {
            return;
        }
        for (Map.Entry<String, RenewEntry> entry : renewEntries.entrySet())
        {
            String key = entry.getKey();
            RenewEntry renew = entry.getValue();
            try
            {
                Long ok = redisTemplate.execute(renewScript, List.of(key), renew.value, String.valueOf(renew.leaseMs));
                if (ok == null || ok == 0L)
                {
                    renewEntries.remove(key);
                    log.warn("分布式锁续约失败，键已不存在（租约可能已到期）：{}", key);
                }
            }
            catch (RuntimeException e)
            {
                // 续约失败不抛异常打断巡检：Redis 恢复后下一轮自动续上；
                // 若持续不可用，固定租约自然到期释放锁，不会永久死锁
                log.warn("分布式锁续约异常（下轮重试）：{}，{}", key, e.getMessage());
            }
        }
    }

    @PreDestroy
    public void shutdown()
    {
        watchdog.shutdownNow();
    }

    /** 租约参数校验：固定租约 >0；负值 = 看门狗续期模式（绝对值为基础租约） */
    static void requireLease(String name, long leaseTimeMs)
    {
        if (leaseTimeMs == 0L)
        {
            throw new LockException("锁租约不能为 0：" + name);
        }
    }

    /** 续期登记项：持有者标识 + 基础租约 */
    private static final class RenewEntry
    {
        final String value;
        final long leaseMs;

        RenewEntry(String value, long leaseMs)
        {
            this.value = value;
            this.leaseMs = leaseMs;
        }
    }

    /** 供监控/测试读取续期登记数 */
    public int renewingCount()
    {
        return renewEntries.size();
    }

    /** 供测试读取重试间隔 */
    public static long retryInterval()
    {
        return RETRY_INTERVAL_MS;
    }
}
