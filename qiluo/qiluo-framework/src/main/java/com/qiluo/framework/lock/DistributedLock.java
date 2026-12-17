package com.qiluo.framework.lock;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 分布式锁注解（基于 {@link com.qiluo.common.core.lock.LockTemplate} 的 AOP 声明式用法）。
 *
 * 锁键 = prefix + separator + key 表达式求值（SpEL，可用 #参数名 / #root.methodName）；
 * 默认未获取到锁即抛 {@link com.qiluo.common.core.lock.LockException}（fail-fast 保证关键区不被并发穿透）。
 *
 * <pre>
 *   &#64;DistributedLock(key = "'order:' + #orderId", waitTime = 3000)
 *   public void pay(Long orderId) { ... }
 * </pre>
 *
 * @author qiluo
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DistributedLock
{
    /** 锁键前缀 */
    String prefix() default "qiluo:lock";

    /** 锁键业务部分（SpEL 表达式，如 "'order:' + #orderId"） */
    String key();

    /** 前缀与键的分隔符 */
    String separator() default ":";

    /** 获取锁最大等待毫秒数；0 = 尝试一次即失败 */
    long waitTime() default 0L;

    /** 租约毫秒数；&lt;0 启用看门狗续期（绝对值为基础租约） */
    long leaseTime() default 30000L;

    /** 未获取到锁时是否抛异常；false = 记日志并直接跳过方法执行（返回 null） */
    boolean failFast() default true;
}
