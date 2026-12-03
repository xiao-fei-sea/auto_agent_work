package com.office.ai.agent;

import java.util.LinkedHashMap;
import java.util.Map;

import lombok.Data;

/**
 * Agent 步骤执行结果（W4.1.1）。
 *
 * <p>{@code needConfirm=true} 表示该步骤命中敏感操作，执行器必须把执行挂起为
 * WAITING_CONFIRM 并生成确认记录，待人工确认后再继续。</p>
 */
@Data
public class AgentResult {

    /** 是否执行成功 */
    private boolean success;

    /** 面向用户的提示信息 */
    private String message;

    /** 输出数据（落库到 agent_step.output_data，并进入后续步骤变量） */
    private Map<String, Object> data = new LinkedHashMap<>();

    /** 失败时的错误码，对应 ResultCode 的 code */
    private Integer errorCode;

    /** 是否需要人工确认 */
    private boolean needConfirm;

    /** 确认类型：SEND_NOTIFICATION / DELETE_FILE / CANCEL_SCHEDULE 等 */
    private String confirmType;

    public static AgentResult success(String message, Map<String, Object> data) {
        AgentResult result = new AgentResult();
        result.setSuccess(true);
        result.setMessage(message);
        if (data != null) {
            result.setData(data);
        }
        return result;
    }

    public static AgentResult success(String message) {
        return success(message, null);
    }

    public static AgentResult fail(Integer errorCode, String message) {
        AgentResult result = new AgentResult();
        result.setSuccess(false);
        result.setErrorCode(errorCode);
        result.setMessage(message);
        return result;
    }

    /** 敏感动作：挂起等待人工确认 */
    public static AgentResult needConfirm(String confirmType, String message, Map<String, Object> data) {
        AgentResult result = success(message, data);
        result.setNeedConfirm(true);
        result.setConfirmType(confirmType);
        return result;
    }
}
