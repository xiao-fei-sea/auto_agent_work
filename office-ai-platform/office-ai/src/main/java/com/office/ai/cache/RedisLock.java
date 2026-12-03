package com.office.ai.cache;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;

/**
 * 分布式锁（W5.3.2）。
 *
 * <p>基于 {@code SET key owner NX PX ttl} 加锁，释放时用 Lua 脚本比对持有者后删除，
 * 避免误删他人锁。同一执行只允许一个消费者处理，防止消息重复投递导致步骤并发执行。</p>
 *
 * <p>Redis 不可用时降级为「无锁模式」：返回 {@link #NO_LOCK} 让调用方继续执行，
 * 保证单机演示环境 Redis 故障时主链路仍可用（幂等由步骤状态与 CAS 兜底）。</p>
 */
@Component
public class RedisLock {

    private static final Logger log = LoggerFactory.getLogger(RedisLock.class);

    /** Redis 不可用时的降级标记：调用方照常执行，释放时忽略 */
    public static final String NO_LOCK = "__no_lock__";

    /** 重试间隔（毫秒） */
    private static final long RETRY_INTERVAL_MS = 100L;

    private static final RedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    @Resource(name = "stringRedisTemplate")
    private StringRedisTemplate redisTemplate;

    /**
     * 获取锁，等待超时返回 null。
     *
     * @param key        锁键
     * @param waitMillis 最长等待时间（毫秒），0 表示只尝试一次
     * @param ttlMillis  锁自动过期时间（毫秒），防止持有者崩溃导致死锁
     * @return 持有者标识；未获取到返回 null；Redis 不可用返回 {@link #NO_LOCK}
     */
    public String acquire(String key, long waitMillis, long ttlMillis) {
        String owner = UUID.randomUUID().toString().replace("-", "");
        long deadline = System.currentTimeMillis() + Math.max(0, waitMillis);
        try {
            do {
                if (Boolean.TRUE.equals(redisTemplate.opsForValue()
                        .setIfAbsent(key, owner, Duration.ofMillis(ttlMillis)))) {
                    return owner;
                }
                if (System.currentTimeMillis() >= deadline) {
                    return null;
                }
                Thread.sleep(RETRY_INTERVAL_MS);
            } while (true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("获取分布式锁失败，降级为无锁执行：{}，{}", key, e.getMessage());
            return NO_LOCK;
        }
    }

    /** 释放锁：仅当持有者一致时删除 */
    public void release(String key, String owner) {
        if (owner == null || NO_LOCK.equals(owner)) {
            return;
        }
        try {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(key), owner);
        } catch (Exception e) {
            log.warn("释放分布式锁失败：{}，{}", key, e.getMessage());
        }
    }
}
