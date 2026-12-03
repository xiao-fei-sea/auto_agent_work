package com.office.ai.agent.impl;

import org.springframework.stereotype.Component;

import com.office.ai.agent.AbstractToolAgent;
import com.office.ai.agent.ActionType;
import com.office.ai.agent.AgentContext;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentType;

/**
 * 通知 Agent（W4.3.6）。
 *
 * <p>发送站内通知属于敏感动作（{@link ActionType#SEND_NOTIFICATION}），
 * 计划校验阶段已强制 needConfirm，执行器据此先转人工确认，确认后才调度到本 Agent。</p>
 */
@Component
public class NotificationAgent extends AbstractToolAgent {

    @Override
    public String getAgentType() {
        return AgentType.NOTIFICATION.name();
    }

    @Override
    public AgentResult execute(AgentContext context) {
        ActionType action = resolveAction(context);
        if (action == null) {
            return unsupportedAction(context);
        }
        return action == ActionType.SEND_NOTIFICATION
                ? callTool(action, context, context.getParams())
                : unsupportedAction(context);
    }
}
