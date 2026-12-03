package com.office.admin.aspect;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.office.admin.entity.SysOperationLog;
import com.office.admin.mapper.SysOperationLogMapper;
import com.office.common.annotation.OperationLog;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;

import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 操作日志切面（W7.1.3）。
 *
 * <p>拦截标注了 {@link OperationLog} 的业务方法，记录操作人、模块、操作描述、
 * Java 方法、请求方式与 URL、脱敏后的请求参数、IP、耗时与成败状态。</p>
 *
 * <p>两点约束：日志写入走独立单线程守护线程池异步完成，数据库异常只告警不抛出，
 * 保证审计失败不影响业务主流程；参数序列化按字段名脱敏，密码、令牌、手机号等
 * 敏感值不落库。</p>
 */
@Aspect
@Component
public class OperationLogAspect {

    private static final Logger log = LoggerFactory.getLogger(OperationLogAspect.class);

    /** 需要整体遮蔽的敏感字段名（统一小写比较） */
    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "oldpassword", "newpassword", "confirmpassword",
            "token", "accesstoken", "refreshtoken", "authorization",
            "secret", "apikey", "api_key", "phone", "mobile", "idcard");

    private static final int MAX_PARAM_LENGTH = 2000;

    private static final int MAX_ERROR_LENGTH = 500;

    private static final int MAX_METHOD_LENGTH = 255;

    @Resource
    private SysOperationLogMapper operationLogMapper;

    @Resource
    private ObjectMapper objectMapper;

    /** 单线程异步落库，避免审计写入拖慢接口响应 */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "operation-log-writer");
        thread.setDaemon(true);
        return thread;
    });

    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint point, OperationLog operationLog) throws Throwable {
        long startTime = System.currentTimeMillis();
        // 登录信息与请求信息必须在业务线程采集，异步线程中没有安全上下文与请求上下文
        LoginUser loginUser = SecurityUtils.getLoginUser();
        String method = buildMethodName(point);
        String requestUrl = currentRequestUrl();

        Object result;
        try {
            result = point.proceed();
        } catch (Throwable ex) {
            record(operationLog, loginUser, method, requestUrl, point.getArgs(),
                    System.currentTimeMillis() - startTime, 0, describeError(ex));
            throw ex;
        }
        record(operationLog, loginUser, method, requestUrl, point.getArgs(),
                System.currentTimeMillis() - startTime, 1, null);
        return result;
    }

    /**
     * 组装并异步保存日志；任何异常都只记告警，不影响业务。
     */
    private void record(OperationLog operationLog, LoginUser loginUser, String method, String requestUrl,
            Object[] args, long duration, int status, String error) {
        try {
            SysOperationLog entity = new SysOperationLog();
            entity.setOperatorId(loginUser == null ? null : loginUser.getId());
            entity.setModule(operationLog.module());
            entity.setOperation(operationLog.operation());
            entity.setMethod(truncate(method, MAX_METHOD_LENGTH));
            entity.setRequestUrl(truncate(requestUrl, 500));
            entity.setRequestParams(maskParams(args));
            entity.setResponseData(error);
            entity.setIp(currentIp());
            entity.setDuration(duration);
            entity.setStatus(status);

            executor.execute(() -> {
                try {
                    operationLogMapper.insert(entity);
                } catch (Exception ex) {
                    log.warn("操作日志写入失败：{}", ex.getMessage());
                }
            });
        } catch (Exception ex) {
            log.warn("操作日志组装失败：{}", ex.getMessage());
        }
    }

    private String buildMethodName(ProceedingJoinPoint point) {
        return point.getSignature().getDeclaringType().getSimpleName() + "#" + point.getSignature().getName();
    }

    /**
     * 请求方式 + 请求路径，如 {@code POST /api/tasks}；无请求上下文时返回空。
     */
    private String currentRequestUrl() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        String path = request.getRequestURI();
        String query = maskQuery(request.getQueryString());
        return request.getMethod() + " " + (query == null ? path : path + "?" + query);
    }

    /**
     * URL 查询串脱敏：token 等敏感参数可能出现在查询串中，按字段名整体遮蔽。
     */
    private String maskQuery(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        return Arrays.stream(query.split("&"))
                .map(item -> {
                    int index = item.indexOf('=');
                    if (index <= 0) {
                        return item;
                    }
                    String key = item.substring(0, index);
                    return SENSITIVE_KEYS.contains(key.toLowerCase(Locale.ROOT)) ? key + "=******" : item;
                })
                .collect(Collectors.joining("&"));
    }

    private String currentIp() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        return realIp != null && !realIp.isBlank() ? realIp.trim() : request.getRemoteAddr();
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    /**
     * 参数序列化并脱敏，超长截断；序列化失败退化为 toString。
     */
    private String maskParams(Object[] args) {
        if (args == null || args.length == 0) {
            return null;
        }
        try {
            JsonNode node = objectMapper.valueToTree(args);
            maskNode(node);
            return truncate(objectMapper.writeValueAsString(node), MAX_PARAM_LENGTH);
        } catch (Exception ex) {
            return truncate(Arrays.toString(args), MAX_PARAM_LENGTH);
        }
    }

    private void maskNode(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            List<String> fieldNames = new ArrayList<>();
            objectNode.fieldNames().forEachRemaining(fieldNames::add);
            for (String fieldName : fieldNames) {
                if (SENSITIVE_KEYS.contains(fieldName.toLowerCase(Locale.ROOT))) {
                    objectNode.put(fieldName, "******");
                } else {
                    maskNode(objectNode.get(fieldName));
                }
            }
        } else if (node instanceof ArrayNode arrayNode) {
            arrayNode.forEach(this::maskNode);
        }
    }

    private String describeError(Throwable ex) {
        String message = ex.getMessage();
        return truncate(ex.getClass().getSimpleName() + (message == null ? "" : ": " + message), MAX_ERROR_LENGTH);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }
}
