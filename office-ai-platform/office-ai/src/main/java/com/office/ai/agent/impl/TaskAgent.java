package com.office.ai.agent.impl;

import org.springframework.stereotype.Component;

import com.office.ai.agent.AbstractToolAgent;
import com.office.ai.agent.ActionType;
import com.office.ai.agent.AgentContext;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentType;

/**
 * 任务 Agent（W4.3.1）。
 *
 * <p>负责创建、修改、分配、查询任务，全部通过 {@code ToolRegistry} 调用任务工具，
 * 不直接操作 TaskService，保证权限校验与调用记录链路一致。</p>
 */
@Component
public class TaskAgent extends AbstractToolAgent {

    @Override
    public String getAgentType() {
        return AgentType.TASK.name();
    }

    @Override
    public AgentResult execute(AgentContext context) {
        ActionType action = resolveAction(context);
        if (action == null) {
            return unsupportedAction(context);
        }
        return switch (action) {
            case CREATE_TASK, UPDATE_TASK, ASSIGN_TASK, QUERY_TASK ->
                    callTool(action, context, context.getParams());
            default -> unsupportedAction(context);
        };
    }
}
