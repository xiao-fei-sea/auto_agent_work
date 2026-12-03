package com.office.ai.cache;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;

/**
 * 执行状态缓存（W5.3.1）。
 *
 * <p>执行状态迁移时同步写入 Redis（key {@code agent:execution:status:{executionId}}，
 * 有效期 10 分钟），供执行详情轮询走快路径读取；缓存未命中或 Redis 不可用时回源数据库，
 * 缓存异常只告警不影响主链路。</p>
 */
@Component
public class ExecutionStatusCache {

    private static final Logger log = LoggerFactory.getLogger(ExecutionStatusCache.class);

    public static final String KEY_PREFIX = "agent:execution:status:";

    public static final Duration TTL = Duration.ofMinutes(10);

    @Resource(name = "stringRedisTemplate")
    private StringRedisTemplate redisTemplate;

    /** 写入或刷新执行状态 */
    public void put(Long executionId, String status) {
        if (executionId == null || status == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key(executionId), status, TTL);
        } catch (Exception e) {
            log.warn("写入执行状态缓存失败：execution={}，{}", executionId, e.getMessage());
        }
    }

    /** 读取执行状态，未命中或异常返回 null */
    public String get(Long executionId) {
        if (executionId == null) {
            return null;
        }
        try {
            return redisTemplate.opsForValue().get(key(executionId));
        } catch (Exception e) {
            log.warn("读取执行状态缓存失败：execution={}，{}", executionId, e.getMessage());
            return null;
        }
    }

    /** 清除执行状态缓存 */
    public void evict(Long executionId) {
        if (executionId == null) {
            return;
        }
        try {
            redisTemplate.delete(key(executionId));
        } catch (Exception e) {
            log.warn("清除执行状态缓存失败：execution={}，{}", executionId, e.getMessage());
        }
    }

    private String key(Long executionId) {
        return KEY_PREFIX + executionId;
    }
}
