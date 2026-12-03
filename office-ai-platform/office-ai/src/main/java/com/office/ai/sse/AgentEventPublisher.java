package com.office.ai.sse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * SSE 事件发布器（W6.2.1）。
 *
 * <p>按执行维护：</p>
 * <ul>
 *   <li>emitter 注册表：同一执行允许前端重复订阅（如刷新页面），全部可接收；</li>
 *   <li>事件缓冲：每个执行最多保留最近 200 条，供 Last-Event-ID 断线续传；</li>
 *   <li>eventId：按执行自增，保证续传顺序；</li>
 *   <li>结束关闭：执行终态事件发布后关闭全部连接，并延迟清理缓冲，
 *       避免后续查询拿不到历史事件。</li>
 * </ul>
 */
@Component
public class AgentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AgentEventPublisher.class);

    /** 每个执行保留的事件缓冲上限 */
    public static final int MAX_BUFFER_SIZE = 200;

    /** 单连接最长存活时间：30 分钟 */
    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;

    private final Map<Long, List<AgentEvent>> buffers = new ConcurrentHashMap<>();

    private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    private final Map<Long, AtomicLong> eventIds = new ConcurrentHashMap<>();

    /**
     * 订阅执行事件流。
     *
     * @param executionId 执行 ID
     * @param lastEventId 客户端已收到的最大事件 ID，空表示从头（缓冲内）推送
     */
    public SseEmitter subscribe(Long executionId, Long lastEventId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        List<SseEmitter> list = emitters.computeIfAbsent(executionId, key -> new CopyOnWriteArrayList<>());
        list.add(emitter);
        emitter.onCompletion(() -> remove(executionId, emitter));
        emitter.onTimeout(() -> remove(executionId, emitter));
        emitter.onError(e -> remove(executionId, emitter));

        // 续传：补发 lastEventId 之后的缓冲事件
        List<AgentEvent> history = buffers.getOrDefault(executionId, List.of());
        long from = lastEventId == null ? 0L : lastEventId;
        for (AgentEvent event : history) {
            if (event.getEventId() != null && event.getEventId() > from) {
                send(emitter, event);
            }
        }
        return emitter;
    }

    /** 发布事件：补齐 eventId、写缓冲、推送给所有在线连接；结束事件发布后关闭连接 */
    public void publish(AgentEvent event) {
        if (event == null || event.getExecutionId() == null) {
            return;
        }
        Long executionId = event.getExecutionId();
        if (event.getEventId() == null) {
            event.setEventId(eventIds.computeIfAbsent(executionId, key -> new AtomicLong()).incrementAndGet());
        }
        if (event.getTimestamp() == null) {
            event.setTimestamp(java.time.LocalDateTime.now());
        }
        List<AgentEvent> buffer = buffers.computeIfAbsent(executionId, key -> new CopyOnWriteArrayList<>());
        buffer.add(event);
        while (buffer.size() > MAX_BUFFER_SIZE) {
            buffer.remove(0);
        }
        for (SseEmitter emitter : emitters.getOrDefault(executionId, List.of())) {
            send(emitter, event);
        }
        if (AgentEventTypes.FINISH.equals(event.getEventType())) {
            complete(executionId);
        }
    }

    /** 关闭某执行的全部连接 */
    public void complete(Long executionId) {
        List<SseEmitter> list = emitters.remove(executionId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.complete();
            } catch (Exception e) {
                log.debug("关闭 SSE 连接异常：execution={}，{}", executionId, e.getMessage());
            }
        }
    }

    /** 查询缓冲事件（供测试与排查） */
    public List<AgentEvent> history(Long executionId) {
        return new ArrayList<>(buffers.getOrDefault(executionId, List.of()));
    }

    private void send(SseEmitter emitter, AgentEvent event) {
        try {
            emitter.send(SseEmitter.event()
                    .id(String.valueOf(event.getEventId()))
                    .name(event.getEventType())
                    .data(event));
        } catch (IOException | IllegalStateException e) {
            log.debug("SSE 推送失败，移除连接：execution={}，{}", event.getExecutionId(), e.getMessage());
            remove(event.getExecutionId(), emitter);
        }
    }

    private void remove(Long executionId, SseEmitter emitter) {
        List<SseEmitter> list = emitters.get(executionId);
        if (list != null) {
            list.remove(emitter);
        }
    }
}
