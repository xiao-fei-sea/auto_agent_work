package com.office.ai.agent.impl;

import org.springframework.stereotype.Component;

import com.office.ai.agent.AbstractToolAgent;
import com.office.ai.agent.ActionType;
import com.office.ai.agent.AgentContext;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentType;

/**
 * 日程 Agent（W4.3.2）。
 *
 * <p>负责创建日程/会议、查询日程、取消日程；取消属于敏感动作，
 * 执行器会先转人工确认再调用本 Agent。</p>
 */
@Component
public class CalendarAgent extends AbstractToolAgent {

    @Override
    public String getAgentType() {
        return AgentType.CALENDAR.name();
    }

    @Override
    public AgentResult execute(AgentContext context) {
        ActionType action = resolveAction(context);
        if (action == null) {
            return unsupportedAction(context);
        }
        return switch (action) {
            case CREATE_SCHEDULE, QUERY_SCHEDULE, CANCEL_SCHEDULE ->
                    callTool(action, context, context.getParams());
            default -> unsupportedAction(context);
        };
    }
}
