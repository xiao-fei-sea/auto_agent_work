package com.office.ai.planner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.office.ai.agent.ExecutionStatus;
import com.office.ai.entity.AgentStep;
import com.office.ai.support.JsonUtils;

import lombok.Data;

/**
 * 计划中的单个步骤（W4.2.2）。
 *
 * <p>{@code dependsOn} 存放前序步骤编码，执行器据此做 DAG 调度；
 * {@code needConfirm} 由校验器按 action 的敏感标记强制修正，不信任模型输出。</p>
 */
@Data
public class AgentStepPlan {

    /** 步骤编码，如 S1，同一次执行内唯一 */
    private String stepId;

    /** Agent 类型：TASK / CALENDAR / FILE / NOTIFICATION / REVIEWER */
    private String agent;

    /** 动作类型，取值见 ActionType */
    private String action;

    /** 步骤说明，可直接展示给用户 */
    private String description;

    /** 依赖的步骤编码 */
    private List<String> dependsOn = new ArrayList<>();

    /** 步骤参数，键为工具参数名 */
    private Map<String, Object> params = new LinkedHashMap<>();

    /** 是否敏感操作需人工确认 */
    private boolean needConfirm;

    /**
     * 转换为步骤实体，用于落库。
     *
     * @param executionId 执行主表 ID
     * @param stepNo      步骤序号，从 1 开始
     */
    public AgentStep toStepEntity(Long executionId, int stepNo) {
        AgentStep step = new AgentStep();
        step.setExecutionId(executionId);
        step.setStepNo(stepNo);
        step.setStepCode(stepId);
        step.setAgentType(agent);
        step.setActionType(action);
        step.setDescription(description);
        step.setDependsOn(dependsOn == null || dependsOn.isEmpty()
                ? null : JsonUtils.toJson(dependsOn));
        step.setInputData(params == null || params.isEmpty()
                ? null : JsonUtils.toJson(params));
        step.setStatus(ExecutionStatus.PENDING.name());
        step.setRetryCount(0);
        return step;
    }
}
