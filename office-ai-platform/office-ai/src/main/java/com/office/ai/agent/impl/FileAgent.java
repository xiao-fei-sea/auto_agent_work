package com.office.ai.agent.impl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.agent.AbstractToolAgent;
import com.office.ai.agent.ActionType;
import com.office.ai.agent.AgentContext;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentType;
import com.office.common.result.ResultCode;

/**
 * 文件 Agent（W4.3.3）。
 *
 * <p>搜索文件直接调用 searchFile；生成摘要时若计划只给了文件名关键字，
 * 先按关键字定位文件再调用 summarizeFile，避免把关键字当文件 ID。</p>
 */
@Component
public class FileAgent extends AbstractToolAgent {

    @Override
    public String getAgentType() {
        return AgentType.FILE.name();
    }

    @Override
    public AgentResult execute(AgentContext context) {
        ActionType action = resolveAction(context);
        if (action == null) {
            return unsupportedAction(context);
        }
        return switch (action) {
            case SEARCH_FILE -> callTool(action, context, context.getParams());
            case SUMMARIZE_FILE -> summarize(context);
            default -> unsupportedAction(context);
        };
    }

    private AgentResult summarize(AgentContext context) {
        Map<String, Object> params = new LinkedHashMap<>(context.getParams());
        if (params.get("fileId") == null) {
            String keyword = params.get("keyword") == null ? null : String.valueOf(params.get("keyword")).trim();
            if (!StringUtils.hasText(keyword)) {
                return AgentResult.fail(ResultCode.PLAN_INVALID.getCode(), "生成文件摘要需要 fileId 或文件名关键字");
            }
            AgentResult searched = callTool(ActionType.SEARCH_FILE, context, Map.of("keyword", keyword));
            if (!searched.isSuccess()) {
                return searched;
            }
            Object raw = searched.getData().get("files");
            if (!(raw instanceof List<?> files) || files.isEmpty()) {
                return AgentResult.fail(ResultCode.NOT_FOUND.getCode(), "未找到匹配文件：" + keyword);
            }
            Object first = files.get(0);
            if (first instanceof Map<?, ?> file && file.get("id") != null) {
                params.put("fileId", file.get("id"));
            } else {
                return AgentResult.fail(ResultCode.NOT_FOUND.getCode(), "未找到匹配文件：" + keyword);
            }
        }
        params.remove("keyword");
        return callTool(ActionType.SUMMARIZE_FILE, context, params);
    }
}
