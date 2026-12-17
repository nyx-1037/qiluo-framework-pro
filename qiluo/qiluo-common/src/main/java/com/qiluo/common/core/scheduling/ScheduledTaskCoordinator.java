package com.qiluo.common.core.scheduling;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.qiluo.common.constant.CacheConstants;
import com.qiluo.common.core.lock.LockException;
import com.qiluo.common.core.lock.LockKey;
import com.qiluo.common.core.lock.LockTemplate;

/**
 * 任务准入协调器：一次执行能否开跑的三道判定（按序）——
 * <ol>
 * <li><b>节点准入</b>：SERIAL 策略下上次未结束则本次跳过（AtomicBoolean CAS，无锁化）；</li>
 * <li><b>集群准入</b>：CLUSTER 作用域抢分布式锁（租约 30 秒 + 看门狗续期，进程崩溃 30 秒后自动移交）；</li>
 * <li><b>锁降级策略</b>：Redis 故障时默认 SKIP（宁可不跑也不双跑），可配置为 RUN（牺牲全局互斥保本地执行）。</li>
 * </ol>
 * 准入与退出严格配对（成对调用 admit / release），退出负责释放集群锁与节点运行标记。
 *
 * @author qiluo
 */
@Component
public class ScheduledTaskCoordinator
{
    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskCoordinator.class);

    /** 集群锁基础租约（毫秒，看门狗续期模式） */
    private static final long CLUSTER_LOCK_LEASE_MS = -30_000L;

    @Autowired
    private LockTemplate lockTemplate;

    @Autowired
    private SchedulingProperties properties;

    /** taskKey -> 节点内运行标记 */
    private final Map<String, Boolean> running = new ConcurrentHashMap<>();

    /**
     * 准入结果：允许时携带本次持有的集群锁（退出时释放）
     */
    public static final class Admission
    {
        private final boolean allowed;
        private final TaskSkipCode skipCode;
        private final String skipReason;
        private final LockKey clusterLock;

        private Admission(boolean allowed, TaskSkipCode skipCode, String skipReason, LockKey clusterLock)
        {
            this.allowed = allowed;
            this.skipCode = skipCode;
            this.skipReason = skipReason;
            this.clusterLock = clusterLock;
        }

        public boolean isAllowed()
        {
            return allowed;
        }

        public TaskSkipCode getSkipCode()
        {
            return skipCode;
        }

        public String getSkipReason()
        {
            return skipReason;
        }

        public LockKey getClusterLock()
        {
            return clusterLock;
        }
    }

    /**
     * 申请执行资格（必须与 {@link #release} 成对使用）
     *
     * @param task 任务定义
     * @param ctx  执行上下文
     */
    public Admission admit(ScheduledTask task, TaskExecutionContext ctx)
    {
        // 1、节点内并发控制
        if (task.getConcurrency() == TaskConcurrency.SERIAL)
        {
            if (running.putIfAbsent(task.getTaskKey(), Boolean.TRUE) != null)
            {
                return denied(TaskSkipCode.RUNNING, "节点内上次执行未结束（" + NodeIdHolder.get() + "）");
            }
        }
        // 2、集群互斥
        if (task.getScope() == TaskScope.CLUSTER)
        {
            String lockName = CacheConstants.LOCK_KEY + "job:" + task.getTaskKey();
            try
            {
                LockKey lockKey = lockTemplate.tryAcquire(lockName, 0L, CLUSTER_LOCK_LEASE_MS);
                if (lockKey == null)
                {
                    clearRunning(task);
                    return denied(TaskSkipCode.CLUSTER_BUSY, "集群内其他节点正在执行：" + task.getTaskKey());
                }
                return new Admission(true, null, null, lockKey);
            }
            catch (LockException e)
            {
                clearRunning(task);
                if ("RUN".equalsIgnoreCase(properties.getLockFailStrategy()))
                {
                    log.error("集群锁不可用，按策略降级执行（无集群互斥）：{}，{}", task.getTaskKey(), e.getMessage());
                    return new Admission(true, null, null, null);
                }
                log.error("集群锁不可用，按策略跳过本次执行：{}，{}", task.getTaskKey(), e.getMessage());
                return denied(TaskSkipCode.LOCK_FAIL, e.getMessage());
            }
        }
        return new Admission(true, null, null, null);
    }

    /**
     * 退出执行资格：释放集群锁 + 清除节点运行标记（幂等，重复调用安全；admission 为 null 时仅清理运行标记）
     */
    public void release(ScheduledTask task, Admission admission)
    {
        clearRunning(task);
        if (admission != null && admission.getClusterLock() != null)
        {
            lockTemplate.release(admission.getClusterLock());
        }
    }

    private void clearRunning(ScheduledTask task)
    {
        if (task.getConcurrency() == TaskConcurrency.SERIAL)
        {
            running.remove(task.getTaskKey());
        }
    }

    private Admission denied(TaskSkipCode code, String reason)
    {
        return new Admission(false, code, reason, null);
    }

    /** 当前节点正在执行的任务数（监控展示） */
    public int runningCount()
    {
        return running.size();
    }
}
