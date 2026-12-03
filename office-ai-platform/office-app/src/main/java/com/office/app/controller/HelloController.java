package com.office.app.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 启动冒烟接口。
 *
 * <p>用于 W1.1.5 / W1.2 验收：验证应用可启动、Knife4j 接口文档页（/doc.html）
 * 可访问、MySQL 与 Redis 连通。正式业务接口从 W1.3 起按模块实现在各自 Controller 中。</p>
 */
@RestController
public class HelloController {

    private final JdbcTemplate jdbcTemplate;

    private final StringRedisTemplate redisTemplate;

    public HelloController(JdbcTemplate jdbcTemplate, StringRedisTemplate redisTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.redisTemplate = redisTemplate;
    }

    @GetMapping("/api/hello")
    public Map<String, Object> hello() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("doc", "/doc.html");
        data.put("mysql", checkMysql());
        data.put("redis", checkRedis());
        return Map.of(
                "code", 200,
                "message", "office-ai-platform 启动成功",
                "data", data);
    }

    /** MySQL 连通性检测：执行 SELECT 1 */
    private String checkMysql() {
        try {
            Integer one = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return Integer.valueOf(1).equals(one) ? "OK" : "UNEXPECTED";
        } catch (Exception e) {
            return "FAIL:" + e.getMessage();
        }
    }

    /** Redis 连通性检测：执行 PING */
    private String checkRedis() {
        try {
            String pong = redisTemplate.getConnectionFactory().getConnection().ping();
            return "PONG".equalsIgnoreCase(pong) ? "OK" : "UNEXPECTED";
        } catch (Exception e) {
            return "FAIL:" + e.getMessage();
        }
    }
}
