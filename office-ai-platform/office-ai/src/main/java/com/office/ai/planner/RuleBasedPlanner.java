package com.office.ai.planner;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.support.DateTextParser;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

/**
 * 规则规划器（W4.2.4）。
 *
 * <p>未配置模型密钥或模型输出非法时的兜底：按关键词识别任务 / 日程 / 文件 / 通知意图，
 * 抽取标题、负责人、时间、地点、参与人等参数，生成步骤计划并自动追加 REVIEWER 复核步骤。
 * 生成结果仍要经过 {@code PlanValidator} 校验，规则引擎不绕过任何校验。</p>
 */
@Component
public class RuleBasedPlanner {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final Pattern QUOTED = Pattern.compile("[「“\"《']([^」”\"》']+)[」”\"》']");

    /** 「内容是/标题是」形式的显式标题（W7.3.4） */
    private static final Pattern CONTENT_LABEL = Pattern.compile(
            "(?:任务)?(?:内容|标题|任务名|名称)\\s*(?:是|为|：|:)\\s*([^，,。；;]+)");

    private static final Pattern TASK_VERB = Pattern.compile(
            "(?:帮我|请|麻烦|帮忙|给我|请你|我想|我要)?\\s*"
                    + "(?:创建|新建|添加|建立|安排|生成|建|记|加)(?:一个|一条|个|条|一项)?(?:新的)?(?:任务|待办)"
                    + "[：:，,\\s]*");

    private static final Pattern SCHEDULE_VERB = Pattern.compile(
            "(?:帮我|请|麻烦|帮忙|给我|请你|我想|我要)?\\s*"
                    + "(?:创建|新建|添加|安排|预约|组织|订|约|开)(?:一个|一场|个|场|次)?(?:新的)?(?:日程|会议|会)?"
                    + "[：:，,\\s]*");

    private static final Pattern TIME_PREFIX = Pattern.compile(
            "(明天|今天|后天|大后天|本周|下周|周[一二三四五六日天]|\\d{4}-\\d{1,2}-\\d{1,2}"
                    + "|\\d{1,2}月\\d{1,2}日?|上午|下午|晚上|中午|\\d{1,2}[:：点])");

    private static final Pattern ASSIGNEE_LABEL = Pattern.compile(
            "负责人\\s*(?:是|为|：|:)?\\s*([\\u4e00-\\u9fa5A-Za-z]{2,10}?)"
                    + "(?=[，,。；;\\s]|$|本周|下周|明天|今天|后天|截止|完成|前)");

    private static final Pattern ASSIGNEE_ASSIGN = Pattern.compile(
            "分配给\\s*([\\u4e00-\\u9fa5A-Za-z]{2,10}?)(?=[，,。；;\\s]|$|本周|下周|明天|今天|截止|完成)");

    private static final Pattern ASSIGNEE_GIVE = Pattern.compile(
            "给\\s*([\\u4e00-\\u9fa5]{2,4})\\s*(?:创建|新建|安排|添加|分配)");

    private static final Pattern MEMBER_LABEL = Pattern.compile(
            "(?:参与人|参加人|参会人|与会人|参会人员)\\s*[：:是为]?\\s*([\\u4e00-\\u9fa5A-Za-z、，,和]{2,30})");

    private static final Pattern MEMBER_INVITE = Pattern.compile(
            "邀请\\s*([\\u4e00-\\u9fa5]{2,4}(?:、[\\u4e00-\\u9fa5]{2,4})*)");

    private static final Pattern MEMBER_WITH = Pattern.compile(
            "和\\s*([\\u4e00-\\u9fa5]{2,4})\\s*(?:一起)?\\s*(?:开会|开个会|会议)");

    private static final Pattern LOCATION_LABEL = Pattern.compile(
            "地点\\s*[：:是为]?\\s*([^，,。；;\\s]{2,20})");

    private static final Pattern LOCATION_IN = Pattern.compile(
            "在\\s*([\\u4e00-\\u9fa5A-Za-z0-9]{2,15})\\s*(?:开会|开个会|会议|讨论|进行)");

    private static final Pattern NOTIFY_LEAD = Pattern.compile(
            "^通知(?:一下)?\\s*([\\u4e00-\\u9fa5]{2,4}(?:、[\\u4e00-\\u9fa5]{2,4})*)");

    private static final Pattern NOTIFY_TO = Pattern.compile(
            "(?:发给|发送给|告诉|提醒)\\s*([\\u4e00-\\u9fa5]{2,4}(?:、[\\u4e00-\\u9fa5]{2,4})*)");

    private static final Pattern NOTIFY_GIVE = Pattern.compile(
            "给\\s*([\\u4e00-\\u9fa5]{2,4}?(?:、[\\u4e00-\\u9fa5]{2,4})*)\\s*(?:发送|发)?\\s*通知");

    /**
     * 生成规则计划。
     *
     * @throws BusinessException 需求为空或无法识别可执行意图
     */
    public AgentPlan plan(String userRequest) {
        if (!StringUtils.hasText(userRequest)) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "用户需求不能为空，无法生成执行计划");
        }
        String text = userRequest.trim();
        List<AgentStepPlan> steps = new ArrayList<>();

        if (hasTaskCreateIntent(text) && isCreateSchedule(text)) {
            // 一句话包含多类事务（W4.4.6）：任务与日程各生成一个步骤，二者无依赖可并行执行
            steps.add(createTaskStep(text));
            steps.add(createScheduleStep(text));
            for (int index = 0; index < steps.size(); index++) {
                steps.get(index).setStepId("S" + (index + 1));
            }
            if (containsAny(text, "通知", "提醒")) {
                List<String> dependsOn = steps.stream().map(AgentStepPlan::getStepId).toList();
                steps.add(notificationStep("S" + (steps.size() + 1), text, dependsOn, "任务与日程已安排，请及时处理"));
            }
        } else if (isCreateTask(text)) {
            steps.add(createTaskStep(text));
            if (containsAny(text, "通知", "提醒")) {
                steps.add(notificationStep("S2", text, List.of("S1"), "任务已创建，请及时处理"));
            }
        } else if (isQueryTask(text)) {
            steps.add(queryTaskStep(text));
        } else if (isCreateSchedule(text)) {
            steps.add(createScheduleStep(text));
            if (containsAny(text, "通知", "提醒")) {
                steps.add(notificationStep("S2", text, List.of("S1"), "邀请你参加日程"));
            }
        } else if (isQuerySchedule(text)) {
            steps.add(queryScheduleStep(text));
        } else if (isSummarizeFile(text)) {
            steps.add(summarizeFileStep(text));
        } else if (isSearchFile(text)) {
            steps.add(searchFileStep(text));
        } else if (isSendNotification(text)) {
            steps.add(notificationStep("S1", text, List.of(), text));
        }

        if (steps.isEmpty()) {
            throw new BusinessException(ResultCode.PLAN_INVALID,
                    "暂时无法拆解该需求，当前支持：创建/查询任务、创建/查询日程、搜索/总结文件、发送通知");
        }

        steps.add(verifyStep(steps));
        AgentPlan plan = new AgentPlan();
        plan.setGoal(goalOf(text));
        plan.setSteps(steps);
        return plan;
    }

    // ---------------- 步骤构造 ----------------

    private AgentStepPlan createTaskStep(String text) {
        String title = extractTaskTitle(text);
        if (!StringUtils.hasText(title)) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "请说明任务标题，例如：创建任务 项目评审 负责人张三 本周五截止");
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("title", title);
        String assignee = extractAssignee(text);
        if (StringUtils.hasText(assignee)) {
            params.put("assigneeName", assignee);
        }
        LocalDateTime deadline = DateTextParser.parseDateTime(text, LocalTime.of(18, 0));
        if (deadline != null) {
            params.put("deadline", deadline.format(FORMATTER));
        }
        Integer priority = extractPriority(text);
        if (priority != null) {
            params.put("priority", priority);
        }

        StringBuilder description = new StringBuilder("创建任务：").append(title);
        if (StringUtils.hasText(assignee)) {
            description.append("，负责人 ").append(assignee);
        }
        if (deadline != null) {
            description.append("，截止 ").append(deadline.format(FORMATTER));
        }
        return step("S1", "TASK", "CREATE_TASK", description.toString(), params, List.of(), false);
    }

    private AgentStepPlan queryTaskStep(String text) {
        Map<String, Object> params = new LinkedHashMap<>();
        String keyword = extractKeyword(text);
        if (StringUtils.hasText(keyword)) {
            params.put("keyword", keyword);
        }
        Integer status = extractTaskStatus(text);
        if (status != null) {
            params.put("status", status);
        }
        return step("S1", "TASK", "QUERY_TASK", "查询任务列表", params, List.of(), false);
    }

    private AgentStepPlan createScheduleStep(String text) {
        String title = extractScheduleTitle(text);
        LocalDateTime start = DateTextParser.parseDateTime(text, LocalTime.of(10, 0));
        if (start == null) {
            start = LocalDate.now().plusDays(1).atTime(10, 0);
        }
        LocalDateTime end = start.plusHours(1);

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("title", title);
        params.put("startTime", start.format(FORMATTER));
        params.put("endTime", end.format(FORMATTER));
        params.put("scheduleType", text.contains("会议") ? 1 : 0);
        String location = extractLocation(text);
        if (StringUtils.hasText(location)) {
            params.put("location", location);
        }
        List<String> members = extractMembers(text);
        if (!members.isEmpty()) {
            params.put("memberNames", members);
        }

        StringBuilder description = new StringBuilder(text.contains("会议") ? "创建会议：" : "创建日程：")
                .append(title).append("，时间 ").append(start.format(FORMATTER));
        if (StringUtils.hasText(location)) {
            description.append("，地点 ").append(location);
        }
        if (!members.isEmpty()) {
            description.append("，参与人 ").append(String.join("、", members));
        }
        return step("S1", "CALENDAR", "CREATE_SCHEDULE", description.toString(), params, List.of(), false);
    }

    private AgentStepPlan queryScheduleStep(String text) {
        Map<String, Object> params = new LinkedHashMap<>();
        LocalDate start = DateTextParser.parseDate(text);
        if (start == null && text.contains("本周")) {
            start = LocalDate.now().with(java.time.DayOfWeek.MONDAY);
        }
        if (start != null) {
            params.put("startDate", start.toString());
            params.put("endDate", start.plusDays(6).toString());
        }
        return step("S1", "CALENDAR", "QUERY_SCHEDULE", "查询日程安排", params, List.of(), false);
    }

    private AgentStepPlan searchFileStep(String text) {
        Map<String, Object> params = new LinkedHashMap<>();
        String keyword = extractKeywordWithQuotes(text, "文件", "文档", "搜索", "查找", "找", "有没有", "列出");
        if (StringUtils.hasText(keyword)) {
            params.put("keyword", keyword);
        }
        return step("S1", "FILE", "SEARCH_FILE", "搜索文件", params, List.of(), false);
    }

    private AgentStepPlan summarizeFileStep(String text) {
        String keyword = extractKeywordWithQuotes(text, "文件", "文档", "摘要", "总结", "概括", "提炼");
        if (!StringUtils.hasText(keyword)) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "请说明要总结的文件名，例如：总结文件 需求说明.docx");
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("keyword", keyword);
        return step("S1", "FILE", "SUMMARIZE_FILE", "生成文件摘要：" + keyword, params, List.of(), false);
    }

    private AgentStepPlan notificationStep(String stepId, String text, List<String> dependsOn, String defaultContent) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("title", containsAny(text, "会议", "日程") ? "日程通知" : "办公通知");
        params.put("content", buildNotificationContent(text, defaultContent));
        params.put("notifyType", containsAny(text, "会议", "日程") ? "SCHEDULE" : "TASK");
        List<String> receivers = extractReceivers(text);
        if (receivers.isEmpty()) {
            String assignee = extractAssignee(text);
            if (StringUtils.hasText(assignee)) {
                receivers = List.of(assignee);
            }
        }
        if (!receivers.isEmpty()) {
            params.put("receiverNames", receivers);
        }
        String description = receivers.isEmpty()
                ? "发送通知：" + defaultContent
                : "发送通知给 " + String.join("、", receivers) + "：" + defaultContent;
        return step(stepId, "NOTIFICATION", "SEND_NOTIFICATION", description, params, dependsOn, true);
    }

    private AgentStepPlan verifyStep(List<AgentStepPlan> steps) {
        List<String> dependsOn = new ArrayList<>();
        for (AgentStepPlan step : steps) {
            dependsOn.add(step.getStepId());
        }
        return step("S" + (steps.size() + 1), "REVIEWER", "VERIFY_RESULT",
                "核对各步骤执行结果并汇总", new LinkedHashMap<>(), dependsOn, false);
    }

    private AgentStepPlan step(String stepId, String agent, String action, String description,
                              Map<String, Object> params, List<String> dependsOn, boolean needConfirm) {
        AgentStepPlan step = new AgentStepPlan();
        step.setStepId(stepId);
        step.setAgent(agent);
        step.setAction(action);
        step.setDescription(description);
        step.setParams(params);
        step.setDependsOn(new ArrayList<>(dependsOn));
        step.setNeedConfirm(needConfirm);
        return step;
    }

    // ---------------- 意图识别 ----------------

    private boolean isCreateTask(String text) {
        return text.contains("任务") && TASK_VERB.matcher(text).find();
    }

    /** 任务创建意图（宽松版）：句中出现「任务」与任一创建动词即可，供多意图拆分使用 */
    private boolean hasTaskCreateIntent(String text) {
        return text.contains("任务")
                && containsAny(text, "创建", "新建", "添加", "建立", "安排", "生成", "添加");
    }

    private boolean isQueryTask(String text) {
        return text.contains("任务") && containsAny(text,
                "查询", "查看", "查一下", "查下", "看看", "列出", "有哪些", "多少", "进度", "状态", "列表");
    }

    private boolean isCreateSchedule(String text) {
        if (!hasScheduleNoun(text)) {
            return false;
        }
        if (containsAny(text, "查询", "查看", "看看", "有哪些", "有什么", "多少", "列出", "哪些")) {
            return false;
        }
        if (text.contains("开会")) {
            // 「通知某人明天开会」优先按通知意图处理，避免被误判为创建日程
            return !text.contains("通知");
        }
        // 动词与日程名词相邻（创建日程 / 安排会议 / 组织评审会）
        if (Pattern.compile("(?:创建|新建|添加|安排|预约|组织|订|约|开)\\s*(?:一个|一场|个|场|次)?\\s*(?:新的)?"
                + "(?:日程|会议|评审会|周会|例会)").matcher(text).find()) {
            return true;
        }
        // 动词与名词之间插入时间等信息（安排周五下午两点 项目评审会）
        return containsAny(text, "安排", "预约", "组织") && hasScheduleNoun(text);
    }

    /**
     * 是否为日程/会议类名词（W7.3.4）。
     *
     * <p>除「日程、会议、开会」外，还识别「评审会、周会、例会」等以「会」结尾的短语，
     * 覆盖「安排周五下午两点 项目评审会」这类真实表达。</p>
     */
    private boolean hasScheduleNoun(String text) {
        return containsAny(text, "日程", "会议", "开会")
                || Pattern.compile("[\\u4e00-\\u9fa5]{2}会(?=[，,。；;\\s]|$)").matcher(text).find();
    }

    private boolean isQuerySchedule(String text) {
        return hasScheduleNoun(text)
                && containsAny(text, "查询", "查看", "看看", "有哪些", "有什么", "多少", "列出", "哪些", "吗");
    }

    private boolean isSummarizeFile(String text) {
        return containsAny(text, "文件", "文档") && containsAny(text, "摘要", "总结", "概括", "提炼");
    }

    private boolean isSearchFile(String text) {
        return containsAny(text, "文件", "文档") && containsAny(text, "搜索", "查找", "找", "有没有", "列出", "在哪");
    }

    private boolean isSendNotification(String text) {
        return text.contains("通知")
                && (containsAny(text, "发送", "发给", "推送", "提醒", "告诉", "给")
                || NOTIFY_LEAD.matcher(text).find());
    }

    // ---------------- 参数抽取 ----------------

    private String extractTaskTitle(String text) {
        String source = text;
        if (!TASK_VERB.matcher(source).find()) {
            // 多意图句式（如「安排会议，并创建项目准备任务」）按分句定位任务片段
            for (String clause : source.split("[，,；;。]")) {
                if (clause.contains("任务") && containsAny(clause, "创建", "新建", "添加", "建立", "安排", "生成")) {
                    source = clause;
                    break;
                }
            }
        }
        String title = TASK_VERB.matcher(source).replaceFirst("");
        title = title.replaceAll("^(请|帮我|麻烦|帮忙|给我|请你|我想|我要|需要)+", "");
        title = title.replaceAll("^给\\s*[\\u4e00-\\u9fa5]{2,4}\\s*(?:创建|新建|安排|添加|分配)?\\s*", "");
        title = title.replaceAll("^(并|且|然后|接着|再)\\s*", "");
        title = title.replaceAll("^(?:创建|新建|添加|建立|安排|生成|建|记|加)(?:一个|一条|个|条|一项)?(?:新的)?", "");
        title = title.replaceAll("^(标题|任务名|名称)\\s*[是为：:]*\\s*", "");
        title = title.replaceAll("^(一个|一条|个|条|一项)", "");
        title = title.replaceAll("(?:任务|待办)$", "");
        title = title.split("负责人|负责|指派给|分配给|截止|完成时间|优先级|描述|备注")[0];
        title = TIME_PREFIX.split(title, 2)[0];
        title = title.replaceAll("[，,。；;：:\\s]+$", "").trim();
        if (!StringUtils.hasText(title)) {
            // 「创建一个任务并分配给张三，内容是整理测试报告」：标题放在显式标签后
            Matcher label = CONTENT_LABEL.matcher(text);
            if (label.find()) {
                return label.group(1).trim();
            }
        }
        return title;
    }

    private String extractScheduleTitle(String text) {
        String source = text;
        String[] clauses = source.split("[，,；;。]");
        if (clauses.length > 1) {
            // 多意图句式按分句定位日程片段，避免把任务描述并入日程标题
            for (String clause : clauses) {
                if (hasScheduleNoun(clause)
                        && containsAny(clause, "创建", "新建", "添加", "安排", "预约", "组织", "订", "约", "开")) {
                    source = clause;
                    break;
                }
            }
        }
        String title = SCHEDULE_VERB.matcher(source).replaceFirst("");
        title = title.replaceAll("^(请|帮我|麻烦|帮忙|给我|请你|我想|我要|需要)+", "");
        title = title.replaceAll("^(并|且|然后|接着|再)\\s*", "");
        title = TIME_PREFIX.split(title, 2)[0];
        title = title.replaceAll("在[^，,。；;\\s]{1,20}?(?:开会|开个会|会议|讨论|进行).*$", "");
        title = title.replaceAll("[，,。；;：:\\s]+$", "").trim();
        if (!StringUtils.hasText(title)) {
            // 「安排周五下午两点 项目评审会 邀请张三参加」：去掉动词与时间词后取剩余名词短语
            String rest = SCHEDULE_VERB.matcher(source).replaceFirst("");
            rest = TIME_PREFIX.matcher(rest).replaceAll(" ").trim();
            rest = rest.replaceAll("^(并|且|然后|接着|再)\\s*", "").trim();
            // 中文数字时间（两点/十点半）不在 TIME_PREFIX 的数字分支内，单独清理
            rest = rest.replaceAll("^(?:[一二三四五六七八九十两\\d]{1,3}点(?:半|整)?[\\s，,]*)", "");
            rest = rest.replaceAll("(邀请|参加|参与|通知|地点|在).*$", "");
            rest = rest.replaceAll("[，,。；;：:\\s]*(?:并|且|然后|接着|再)$", "");
            rest = rest.replaceAll("[，,。；;：:\\s]+$", "").trim();
            title = StringUtils.hasText(rest) ? rest : (text.contains("会议") ? "会议" : "日程");
        }
        return title;
    }

    private String extractAssignee(String text) {
        for (Pattern pattern : new Pattern[] {ASSIGNEE_LABEL, ASSIGNEE_ASSIGN, ASSIGNEE_GIVE}) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                return matcher.group(1).trim();
            }
        }
        return null;
    }

    private Integer extractPriority(String text) {
        if (containsAny(text, "高优先级", "紧急", "非常重要", "加急")) {
            return 2;
        }
        if (containsAny(text, "低优先级", "不急", "次要")) {
            return 0;
        }
        if (text.contains("中优先级")) {
            return 1;
        }
        return null;
    }

    private Integer extractTaskStatus(String text) {
        if (containsAny(text, "已完成", "完成的任务")) {
            return 2;
        }
        if (containsAny(text, "进行中", "正在做")) {
            return 1;
        }
        if (containsAny(text, "待开始", "未开始", "还没开始")) {
            return 0;
        }
        return null;
    }

    private String extractLocation(String text) {
        for (Pattern pattern : new Pattern[] {LOCATION_LABEL, LOCATION_IN}) {
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                return matcher.group(1).trim();
            }
        }
        return null;
    }

    private List<String> extractMembers(String text) {
        for (Pattern pattern : new Pattern[] {MEMBER_LABEL, MEMBER_INVITE, MEMBER_WITH}) {
            Matcher matcher = pattern.matcher(text);
            if (!matcher.find()) {
                continue;
            }
            List<String> members = new ArrayList<>();
            for (String token : matcher.group(1).split("[、，,和\\s]+")) {
                String name = token.replaceAll("(一起|开会|会议|参加|参与)$", "").trim();
                if (name.length() >= 2 && name.length() <= 6 && !containsAny(name,
                        "明天", "今天", "下周", "本周", "下午", "上午", "晚上", "会议", "开会")) {
                    members.add(name);
                }
            }
            if (!members.isEmpty()) {
                return members;
            }
        }
        return List.of();
    }

    private List<String> extractReceivers(String text) {
        for (Pattern pattern : new Pattern[] {NOTIFY_LEAD, NOTIFY_TO, NOTIFY_GIVE}) {
            Matcher matcher = pattern.matcher(text);
            if (!matcher.find()) {
                continue;
            }
            List<String> names = new ArrayList<>();
            for (String token : matcher.group(1).split("[、，,]+")) {
                String name = token.replaceAll("(参加|参与|开会|会议|一起)$", "").trim();
                if (name.length() >= 2 && name.length() <= 4) {
                    names.add(name);
                }
            }
            if (!names.isEmpty()) {
                return names;
            }
        }
        return List.of();
    }

    private String extractKeyword(String text) {
        Matcher quoted = QUOTED.matcher(text);
        if (quoted.find()) {
            return quoted.group(1).trim();
        }
        return text.replaceAll("(请|帮我|麻烦|帮忙|查询|查看|查一下|查|看看|列出|显示|我的|所有|全部|一下"
                + "|任务|待办|列表|有哪些|什么|状态|进度|已完成|未完成|进行中|待开始|未开始|吗|呢|？|\\?|。|，|,|\\s)",
                "").trim();
    }

    private String extractKeywordWithQuotes(String text, String... noise) {
        Matcher quoted = QUOTED.matcher(text);
        if (quoted.find()) {
            return quoted.group(1).trim();
        }
        StringBuilder pattern = new StringBuilder("(请|帮我|麻烦|帮忙|一下|的|吗|呢|？|\\?|。|，|,|\\s");
        for (String word : noise) {
            pattern.append("|").append(Pattern.quote(word));
        }
        return text.replaceAll(pattern.append(")").toString(), "").trim();
    }

    private String buildNotificationContent(String text, String defaultContent) {
        String content = text.replaceAll("^(请|帮我|麻烦|帮忙|给|通知|发送|发)+", "").trim();
        if (!StringUtils.hasText(content)) {
            return defaultContent;
        }
        return content.length() > 200 ? content.substring(0, 200) : content;
    }

    private String goalOf(String text) {
        return text.length() > 60 ? text.substring(0, 60) + "…" : text;
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
