package com.qiluo.framework.lock;

import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.qiluo.common.core.lock.LockException;
import com.qiluo.common.core.lock.LockKey;
import com.qiluo.common.core.lock.LockTemplate;

/**
 * @DistributedLock 注解切面：解析锁键 → 获取锁 → 放行业务 → finally 释放。
 *
 * 失败语义由注解 failFast 决定：true 抛 LockException（保护并发关键区），
 * false 记日志跳过执行（适合"本次跑不了无妨"的通知类场景）。
 *
 * @author qiluo
 */
@Aspect
@Component
public class DistributedLockAspect
{
    private static final Logger log = LoggerFactory.getLogger(DistributedLockAspect.class);

    @Autowired
    private LockTemplate lockTemplate;

    private final LockKeyGenerator keyGenerator = new LockKeyGenerator();

    @Around("@annotation(lockAnn)")
    public Object around(ProceedingJoinPoint point, DistributedLock lockAnn) throws Throwable
    {
        Method method = resolveMethod(point);
        String name = keyGenerator.generate(lockAnn.prefix(), lockAnn.key(), lockAnn.separator(), method,
                point.getArgs(), point.getTarget());
        LockKey lockKey = lockTemplate.tryAcquire(name, lockAnn.waitTime(), lockAnn.leaseTime());
        if (lockKey == null)
        {
            if (lockAnn.failFast())
            {
                throw new LockException("未获取到分布式锁（等待 " + lockAnn.waitTime() + "ms 失败）：" + name);
            }
            log.info("[DistributedLock] 未获取到锁，跳过执行：{}", name);
            return null;
        }
        try
        {
            return point.proceed();
        }
        finally
        {
            lockTemplate.release(lockKey);
        }
    }

    /**
     * 取被拦截方法（优先目标类真实方法，兼容 JDK 动态代理下接口方法入参名丢失问题）
     */
    private Method resolveMethod(ProceedingJoinPoint point)
    {
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method method = signature.getMethod();
        try
        {
            return point.getTarget().getClass().getMethod(method.getName(), method.getParameterTypes());
        }
        catch (NoSuchMethodException e)
        {
            return method;
        }
    }
}
