package com.office.common.result;

import lombok.Getter;

/**
 * 统一错误码枚举。
 *
 * <p>错误码定义与《03-接口设计》第 1.2 节保持一致。</p>
 */
@Getter
public enum ResultCode {

    // ---------- 通用状态码 ----------
    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "参数校验失败"),
    UNAUTHORIZED(401, "未登录或 Token 过期"),
    FORBIDDEN(403, "无权限"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "数据冲突或已存在"),
    SERVER_ERROR(500, "服务器内部错误"),

    // ---------- 认证模块 1xxx ----------
    PASSWORD_ERROR(1001, "用户名或密码错误"),
    USER_EXISTS(1002, "用户名已存在"),

    // ---------- Agent 模块 2xxx ----------
    PLAN_INVALID(2001, "执行计划校验失败"),
    AGENT_NOT_EXIST(2002, "Agent 不存在"),
    CIRCULAR_DEPENDENCY(2003, "步骤依赖形成循环"),
    TOO_MANY_STEPS(2004, "超过最大执行步骤数"),
    CONFIRM_REQUIRED(2005, "敏感操作需人工确认"),
    EXEC_CANCELLED(2006, "执行已取消"),
    AI_UNAVAILABLE(2007, "AI 模型服务不可用"),
    MODEL_OUTPUT_INVALID(2008, "模型输出格式非法"),
    CONFIRM_HANDLED(2009, "确认记录已被处理");

    private final int code;

    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
