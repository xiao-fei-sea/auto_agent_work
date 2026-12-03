package com.office.ai.agent;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

/**
 * Agent 注册表（W4.1.2）。
 *
 * <p>启动时把容器中全部 {@link OfficeAgent} 按类型登记；类型重复直接启动失败，
 * 避免同类 Agent 静默覆盖。未知类型抛 {@link ResultCode#AGENT_NOT_EXIST}（2002）。</p>
 */
@Component
public class AgentRegistry {

    private static final Logger log = LoggerFactory.getLogger(AgentRegistry.class);

    private final Map<String, OfficeAgent> agents = new LinkedHashMap<>();

    public AgentRegistry(List<OfficeAgent> agentList) {
        for (OfficeAgent agent : agentList) {
            String type = agent.getAgentType();
            if (type == null || type.isBlank()) {
                throw new IllegalStateException("Agent 类型为空：" + agent.getClass().getName());
            }
            OfficeAgent exist = agents.putIfAbsent(type, agent);
            if (exist != null) {
                throw new IllegalStateException("Agent 类型重复：" + type
                        + "，" + exist.getClass().getName() + " 与 " + agent.getClass().getName());
            }
        }
        log.info("Agent 注册完成，共 {} 个：{}", agents.size(), agents.keySet());
    }

    /** 按类型获取 Agent，未注册抛 2002 */
    public OfficeAgent get(String agentType) {
        OfficeAgent agent = agents.get(agentType);
        if (agent == null) {
            throw new BusinessException(ResultCode.AGENT_NOT_EXIST, "Agent 不存在：" + agentType);
        }
        return agent;
    }

    public boolean contains(String agentType) {
        return agentType != null && agents.containsKey(agentType);
    }

    /** 已注册的 Agent 类型集合（供计划校验使用） */
    public Collection<String> types() {
        return agents.keySet();
    }
}
