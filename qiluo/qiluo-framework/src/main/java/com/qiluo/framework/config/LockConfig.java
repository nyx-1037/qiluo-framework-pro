package com.qiluo.framework.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import com.qiluo.common.core.lock.LocalLockTemplate;
import com.qiluo.common.core.lock.RedisLockTemplate;

/**
 * 并发锁模板装配：
 *
 * <ul>
 * <li>{@link RedisLockTemplate}（@Primary）：多节点分布式互斥，生产默认；</li>
 * <li>{@link LocalLockTemplate}：单节点/本地临界区互斥，无 Redis 依赖场景按名取用。</li>
 * </ul>
 *
 * @author qiluo
 */
@Configuration
public class LockConfig
{
    @Bean
    @Primary
    public RedisLockTemplate redisLockTemplate(RedisTemplate<Object, Object> redisTemplate,
            RedisScript<Long> lockReleaseScript, RedisScript<Long> lockRenewScript)
    {
        return new RedisLockTemplate(redisTemplate, lockReleaseScript, lockRenewScript);
    }

    @Bean
    public LocalLockTemplate localLockTemplate()
    {
        return new LocalLockTemplate();
    }
}
