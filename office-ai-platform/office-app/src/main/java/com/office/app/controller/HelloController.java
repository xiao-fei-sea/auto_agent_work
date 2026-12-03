package com.office.app.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 启动冒烟接口。
 *
 * <p>用于 W1.1.5 验收：验证应用可启动、Knife4j 接口文档页（/doc.html）可访问。
 * 正式业务接口从 W1.3 起按模块实现在各自 Controller 中。</p>
 */
@RestController
public class HelloController {

    @GetMapping("/api/hello")
    public Map<String, Object> hello() {
        return Map.of(
                "code", 200,
                "message", "office-ai-platform 启动成功",
                "data", Map.of("doc", "/doc.html"));
    }
}
