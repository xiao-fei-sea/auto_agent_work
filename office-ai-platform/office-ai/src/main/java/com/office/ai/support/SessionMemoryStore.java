package com.office.ai.support;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.type.TypeReference;

import jakarta.annotation.Resource;

/**
 * 会话短期记忆（W3.2.4）。
 *
 * <p>以 Redis 缓存最近 20 条对话，key 为 {@code agent:session:{sessionId}}，
 * 有效期 30 分钟；Redis 不可用时只记录告警并返回空列表，对话自动回源数据库，
 * 不影响主链路。</p>
 */
@Component
public class SessionMemoryStore {

    private static final Logger log = LoggerFactory.getLogger(SessionMemoryStore.class);

    /** 缓存键前缀 */
    public static final String KEY_PREFIX = "agent:session:";

    /** 过期时间：30 分钟 */
    public static final Duration TTL = Duration.ofMinutes(30);

    /** 保留的最近消息条数 */
    public static final int MAX_MESSAGES = 20;

    /** 按名称注入字符串模板，避免 @Resource 按字段名匹配到 RedisTemplate */
    @Resource(name = "stringRedisTemplate")
    private StringRedisTemplate redisTemplate;

    /**
     * 读取会话记忆，Redis 异常或未命中时返回空列表。
     */
    public List<MemoryMessage> load(Long sessionId) {
        if (sessionId == null) {
            return List.of();
        }
        try {
            String json = redisTemplate.opsForValue().get(key(sessionId));
            if (!StringUtils.hasText(json)) {
                return List.of();
            }
            return JsonUtils.mapper().readValue(json, new TypeReference<List<MemoryMessage>>() {
            });
        } catch (Exception e) {
            log.warn("读取会话记忆失败，回源数据库：session={}，{}", sessionId, e.getMessage());
            return List.of();
        }
    }

    /**
     * 追加一条消息并刷新过期时间，超过 20 条时丢弃最早的消息。
     */
    public void append(Long sessionId, String role, String content) {
        if (sessionId == null || !StringUtils.hasText(role)) {
            return;
        }
        try {
            List<MemoryMessage> messages = new ArrayList<>(load(sessionId));
            messages.add(new MemoryMessage(role, content));
            while (messages.size() > MAX_MESSAGES) {
                messages.remove(0);
            }
            redisTemplate.opsForValue().set(key(sessionId), JsonUtils.toJson(messages), TTL);
        } catch (Exception e) {
            log.warn("写入会话记忆失败：session={}，{}", sessionId, e.getMessage());
        }
    }

    /**
     * 数据库回填：缓存未命中时把最近 20 条历史一次性写入缓存。
     */
    public void backfill(Long sessionId, List<MemoryMessage> messages) {
        if (sessionId == null || messages == null || messages.isEmpty()) {
            return;
        }
        try {
            List<MemoryMessage> limited = messages.size() <= MAX_MESSAGES
                    ? new ArrayList<>(messages)
                    : new ArrayList<>(messages.subList(messages.size() - MAX_MESSAGES, messages.size()));
            redisTemplate.opsForValue().set(key(sessionId), JsonUtils.toJson(limited), TTL);
        } catch (Exception e) {
            log.warn("回填会话记忆失败：session={}，{}", sessionId, e.getMessage());
        }
    }

    /**
     * 清理会话记忆，删除会话时调用。
     */
    public void clear(Long sessionId) {
        if (sessionId == null) {
            return;
        }
        try {
            redisTemplate.delete(key(sessionId));
        } catch (Exception e) {
            log.warn("清理会话记忆失败：session={}，{}", sessionId, e.getMessage());
        }
    }

    private String key(Long sessionId) {
        return KEY_PREFIX + sessionId;
    }

    /** 会话记忆条目 */
    public record MemoryMessage(String role, String content) {
    }
}
