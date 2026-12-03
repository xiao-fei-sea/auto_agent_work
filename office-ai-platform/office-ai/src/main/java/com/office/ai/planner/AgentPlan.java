package com.office.ai.planner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.Data;

/**
 * 执行计划（W4.2.2）。
 *
 * <p>Planner（模型或规则引擎）输出的结构化结果，经 {@code PlanValidator} 校验后
 * 落库为 {@code agent_execution.execution_plan}，并拆分为多个 agent_step。</p>
 */
@Data
public class AgentPlan {

    /** 计划目标，取自用户需求的简要概述 */
    private String goal;

    /** 步骤列表，按执行顺序排列，最多 20 步 */
    private List<AgentStepPlan> steps = new ArrayList<>();

    /** 步骤编码 → 步骤，便于依赖解析 */
    public Map<String, AgentStepPlan> stepMap() {
        Map<String, AgentStepPlan> map = new LinkedHashMap<>();
        if (steps != null) {
            for (AgentStepPlan step : steps) {
                if (step != null && step.getStepId() != null) {
                    map.put(step.getStepId(), step);
                }
            }
        }
        return map;
    }
}
