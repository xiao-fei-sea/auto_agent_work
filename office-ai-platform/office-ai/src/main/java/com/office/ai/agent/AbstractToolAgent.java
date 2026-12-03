package com.office.ai.agent;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.office.ai.tool.ToolContext;
import com.office.ai.tool.ToolRegistry;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

import jakarta.annotation.Resource;

/**
 * 基于工具注册表的 Agent 基类（W4.3.1）。
 *
 * <p>统一封装 {@link ToolRegistry#execute} 调用：身份与权限来自 {@link AgentContext#getToolContext()}，
 * 工具异常统一转成 {@link AgentResult} 失败结果，不向调度层抛出，保证单个步骤失败不影响整体调度记录。</p>
 */
public abstract class AbstractToolAgent implements OfficeAgent {

    private static final Logger log = LoggerFactory.getLogger(AbstractToolAgent.class);

    @Resource
    protected ToolRegistry toolRegistry;

    /**
     * 调用动作绑定的工具。
     *
     * @param action  动作定义（工具名、敏感标记）
     * @param context 步骤上下文
     * @param params  工具参数
     */
    protected AgentResult callTool(ActionType action, AgentContext context, Map<String, Object> params) {
        ToolContext toolContext = context.getToolContext();
        if (toolContext == null) {
            return AgentResult.fail(ResultCode.SERVER_ERROR.getCode(), "缺少工具执行上下文，无法调用工具");
        }
        if (action.getToolName() == null || action.getToolName().isBlank()) {
            return AgentResult.fail(ResultCode.PLAN_INVALID.getCode(), "动作 " + action.name() + " 未绑定工具");
        }
        // 强制以当前 Agent 类型与步骤信息调用，避免上下文被上层误设
        toolContext.setAgentType(getAgentType());
        toolContext.setExecutionId(context.getExecutionId());
        try {
            Map<String, Object> payload = toolRegistry.execute(getAgentType(), toolContext,
                    action.getToolName(), params == null ? Map.of() : params);
            String message = payload.get("message") == null
                    ? action.getToolName() + " 执行成功" : String.valueOf(payload.get("message"));
            return AgentResult.success(message, payload);
        } catch (BusinessException e) {
            log.warn("Agent[{}] 步骤 {} 调用工具 {} 失败：{}", getAgentType(),
                    context.getStepCode(), action.getToolName(), e.getMessage());
            return AgentResult.fail(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Agent[{}] 步骤 {} 调用工具 {} 异常", getAgentType(),
                    context.getStepCode(), action.getToolName(), e);
            return AgentResult.fail(ResultCode.SERVER_ERROR.getCode(),
                    "工具执行异常：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    /** 解析并校验动作属于当前 Agent，非法时返回 null 供调用方报错 */
    protected ActionType resolveAction(AgentContext context) {
        ActionType action = ActionType.of(context.getAction());
        if (action == null) {
            return null;
        }
        AgentType type = AgentType.of(getAgentType());
        return type != null && type.supports(action) ? action : null;
    }

    /** 动作非法时的统一失败结果 */
    protected AgentResult unsupportedAction(AgentContext context) {
        return AgentResult.fail(ResultCode.PLAN_INVALID.getCode(),
                "Agent[" + getAgentType() + "] 不支持动作：" + context.getAction());
    }
}
