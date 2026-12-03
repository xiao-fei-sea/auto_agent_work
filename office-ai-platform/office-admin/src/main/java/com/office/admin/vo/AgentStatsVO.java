package com.office.admin.vo;

import java.util.List;

import lombok.Data;

/**
 * Agent 统计（W7.1.1）：按 Agent 类型的步骤数/成功率/平均耗时，以及工具调用 Top。
 */
@Data
public class AgentStatsVO {

    private List<AgentTypeItem> agentTypes;

    private List<ToolItem> toolTop;

    @Data
    public static class AgentTypeItem {

        private String agentType;

        /** 步骤数（同一 Agent 类型被调度的步骤总量） */
        private Long stepCount;

        private Long successCount;

        /** 成功率（百分比，保留 1 位小数） */
        private Double successRate;

        /** 平均耗时（毫秒） */
        private Double avgDuration;
    }

    @Data
    public static class ToolItem {

        private String toolName;

        private Long callCount;

        private Double successRate;

        private Double avgDuration;
    }
}
