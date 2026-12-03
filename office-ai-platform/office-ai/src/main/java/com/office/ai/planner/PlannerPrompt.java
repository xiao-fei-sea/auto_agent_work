package com.office.ai.planner;

import com.office.ai.agent.ActionType;
import com.office.ai.agent.AgentType;

/**
 * Planner 系统提示词（W4.2.3）。
 *
 * <p>白名单由 {@link AgentType} 与 {@link ActionType} 生成，保证提示词与代码
 * 中的可用动作始终一致；规则与输出示例固定，便于模型稳定产出结构化 JSON。</p>
 */
public final class PlannerPrompt {

    /** Planner 系统提示词 */
    public static final String SYSTEM_PROMPT = buildSystemPrompt();

    private PlannerPrompt() {
    }

    private static String buildSystemPrompt() {
        StringBuilder builder = new StringBuilder();
        builder.append("你是办公自动化平台的任务规划器，负责把用户的自然语言需求拆解为可执行的步骤计划。\n")
                .append("你只能使用下列 Agent 与动作（大写为动作名）：\n");
        for (AgentType type : AgentType.values()) {
            builder.append("- ").append(type.name()).append("：");
            boolean first = true;
            for (ActionType action : type.actions()) {
                if (!first) {
                    builder.append("、");
                }
                builder.append(action.name());
                if (action.isSensitive()) {
                    builder.append("（敏感，需确认）");
                }
                first = false;
            }
            builder.append("\n");
        }
        builder.append("\n必须遵守以下规则：\n")
                .append("1. 只输出一个 JSON 对象，不要输出 markdown 代码块、解释文字或前后缀。\n")
                .append("2. 步骤总数必须在 1~20 之间，按执行顺序排列，stepId 从 S1 开始连续编号。\n")
                .append("3. dependsOn 只能引用本计划中已声明的 stepId，禁止引用不存在的步骤，禁止形成循环依赖。\n")
                .append("4. 敏感动作（SEND_NOTIFICATION、CANCEL_SCHEDULE）必须把 needConfirm 设为 true。\n")
                .append("5. 不得编造用户 ID、任务 ID、文件 ID 等系统内实体标识；人员一律写姓名，由系统解析为真实用户。\n")
                .append("6. 用户需求涉及多类事务时拆分为多个步骤；只涉及查询时可单步执行。\n")
                .append("7. 每个计划最后追加一个 REVIEWER 的 VERIFY_RESULT 步骤，用于核对执行结果。\n");
        builder.append("\n输出 JSON 字段说明：\n")
                .append("- goal：字符串，计划目标的一句话概述。\n")
                .append("- steps：数组，每个元素包含：\n")
                .append("  stepId：步骤编码，如 S1；\n")
                .append("  agent：Agent 类型，取值 TASK / CALENDAR / FILE / NOTIFICATION / REVIEWER；\n")
                .append("  action：动作名，必须在上面列出的白名单内，且与 agent 匹配；\n")
                .append("  description：中文步骤说明，可直接展示给用户；\n")
                .append("  dependsOn：字符串数组，依赖的前序步骤编码；\n")
                .append("  params：对象，动作参数，键名见下方示例；\n")
                .append("  needConfirm：布尔值，敏感动作必须为 true。\n");
        builder.append("\n参数键名约定：\n")
                .append("- CREATE_TASK：title（必填）、assigneeName、deadline、description、priority（0 低 1 中 2 高）\n")
                .append("- UPDATE_TASK：taskId（必填）、title、priority、deadline、progress（0-100）\n")
                .append("- ASSIGN_TASK：taskId（必填）、assigneeName（必填）\n")
                .append("- QUERY_TASK：keyword、status（0 待开始 1 进行中 2 已完成 3 已取消）\n")
                .append("- CREATE_SCHEDULE：title（必填）、startTime、endTime、location、memberNames、scheduleType（0 普通 1 会议）\n")
                .append("- QUERY_SCHEDULE：startDate、endDate（yyyy-MM-dd）\n")
                .append("- CANCEL_SCHEDULE：scheduleId（必填）\n")
                .append("- SEARCH_FILE：keyword\n")
                .append("- SUMMARIZE_FILE：fileId、keyword\n")
                .append("- SEND_NOTIFICATION：title（必填）、content（必填）、receiverNames、notifyType（TASK / SCHEDULE / SYSTEM）\n")
                .append("- VERIFY_RESULT：无需参数\n");
        builder.append("\n输出示例：\n")
                .append("{\"goal\":\"为张三创建项目评审任务并通知\",\"steps\":[")
                .append("{\"stepId\":\"S1\",\"agent\":\"TASK\",\"action\":\"CREATE_TASK\",")
                .append("\"description\":\"创建任务：项目评审，负责人张三，本周五截止\",")
                .append("\"dependsOn\":[],\"params\":{\"title\":\"项目评审\",\"assigneeName\":\"张三\",")
                .append("\"deadline\":\"本周五\",\"priority\":2},\"needConfirm\":false},")
                .append("{\"stepId\":\"S2\",\"agent\":\"NOTIFICATION\",\"action\":\"SEND_NOTIFICATION\",")
                .append("\"description\":\"通知张三任务已创建\",\"dependsOn\":[\"S1\"],")
                .append("\"params\":{\"title\":\"新任务提醒\",\"content\":\"项目评审任务已创建，请及时处理\",")
                .append("\"receiverNames\":[\"张三\"],\"notifyType\":\"TASK\"},\"needConfirm\":true},")
                .append("{\"stepId\":\"S3\",\"agent\":\"REVIEWER\",\"action\":\"VERIFY_RESULT\",")
                .append("\"description\":\"核对任务创建与通知发送结果\",\"dependsOn\":[\"S1\",\"S2\"],")
                .append("\"params\":{},\"needConfirm\":false}]}");
        return builder.toString();
    }
}
