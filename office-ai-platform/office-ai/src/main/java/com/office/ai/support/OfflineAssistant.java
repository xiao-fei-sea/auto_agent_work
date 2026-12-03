package com.office.ai.support;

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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.tool.ToolContext;
import com.office.ai.tool.ToolRegistry;
import com.office.common.exception.BusinessException;

import jakarta.annotation.Resource;

/**
 * 离线规则意图引擎（W3.2.3）。
 *
 * <p>未配置模型密钥或模型服务不可用时，按关键词识别「任务 / 日程 / 文件 / 员工 / 通知」意图，
 * 抽取标题、负责人、时间等参数后统一通过 {@link ToolRegistry} 执行，
 * 因此权限校验、身份注入、调用落库与真实模型链路完全一致。</p>
 */
@Component
public class OfflineAssistant {

    private static final Logger log = LoggerFactory.getLogger(OfflineAssistant.class);

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final Pattern QUOTED = Pattern.compile("[「“\"《']([^」”\"》']+)[」”\"》']");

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
            "给\\s*([\\u4e00-\\u9fa5]{2,4}(?:、[\\u4e00-\\u9fa5]{2,4})*)\\s*(?:发送|发)?\\s*通知");

    @Resource
    private ToolRegistry toolRegistry;

    /**
     * 生成离线回复。
     */
    public String reply(String message, ToolContext context) {
        if (!StringUtils.hasText(message)) {
            return capabilityHint();
        }
        String text = message.trim();
        try {
            if (isCreateTask(text)) {
                return createTask(text, context);
            }
            if (isQueryTask(text)) {
                return queryTask(text, context);
            }
            if (isCreateSchedule(text)) {
                return createSchedule(text, context);
            }
            if (isQuerySchedule(text)) {
                return querySchedule(text, context);
            }
            if (isSummarizeFile(text)) {
                return summarizeFile(text, context);
            }
            if (isSearchFile(text)) {
                return searchFile(text, context);
            }
            if (isSearchEmployee(text)) {
                return searchEmployee(text, context);
            }
            if (isSendNotification(text)) {
                return sendNotification(text, context);
            }
            if (isSubmitApproval(text)) {
                return submitApproval(text, context);
            }
            if (isQueryApproval(text)) {
                return queryApproval(context);
            }
            if (containsAny(text, "审批", "请假", "报销", "申请")) {
                return approvalHint();
            }
            return capabilityHint();
        } catch (BusinessException e) {
            log.warn("离线意图执行失败：{}", e.getMessage());
            return "操作未完成：" + e.getMessage();
        } catch (Exception e) {
            log.warn("离线意图处理异常：{}", e.getMessage(), e);
            return "操作未完成：系统处理异常，请稍后重试或换一种说法。";
        }
    }

    // ---------------- 意图识别 ----------------

    private boolean isCreateTask(String text) {
        return text.contains("任务") && TASK_VERB.matcher(text).find();
    }

    private boolean isQueryTask(String text) {
        return text.contains("任务") && containsAny(text,
                "查询", "查看", "查一下", "查下", "看看", "列出", "有哪些", "多少", "进度", "状态", "列表");
    }

    private boolean isCreateSchedule(String text) {
        if (!containsAny(text, "日程", "会议", "开会")) {
            return false;
        }
        // 「通知某人开会」属于通知意图，不能误判为创建会议
        if (text.contains("通知")) {
            return false;
        }
        if (containsAny(text, "查询", "查看", "看看", "有哪些", "有什么", "多少", "列出", "哪些")) {
            return false;
        }
        return text.contains("开会")
                || containsAny(text, "创建", "新建", "添加", "安排", "预约", "组织", "订", "约", "开");
    }

    private boolean isQuerySchedule(String text) {
        return containsAny(text, "日程", "会议")
                && containsAny(text, "查询", "查看", "看看", "有哪些", "有什么", "多少", "列出", "哪些", "吗");
    }

    private boolean isSummarizeFile(String text) {
        return containsAny(text, "文件", "文档") && containsAny(text, "摘要", "总结", "概括", "提炼");
    }

    private boolean isSearchFile(String text) {
        return containsAny(text, "文件", "文档") && containsAny(text, "搜索", "查找", "找", "有没有", "列出", "在哪");
    }

    private boolean isSearchEmployee(String text) {
        return containsAny(text, "员工", "同事", "人员")
                && containsAny(text, "查询", "查", "找", "搜索", "是谁", "信息", "部门");
    }

    private boolean isSendNotification(String text) {
        return text.contains("通知")
                && (containsAny(text, "发送", "发给", "推送", "提醒", "告诉", "给")
                || NOTIFY_LEAD.matcher(text).find());
    }

    // ---------------- 任务 ----------------

    private String createTask(String message, ToolContext context) {
        String title = extractTaskTitle(message);
        if (!StringUtils.hasText(title)) {
            return "请告诉我任务标题，例如：帮我创建任务「项目评审」，负责人张三，本周五截止。";
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("title", title);
        String assignee = extractAssignee(message);
        if (StringUtils.hasText(assignee)) {
            args.put("assigneeName", assignee);
        }
        LocalDateTime deadline = DateTextParser.parseDateTime(message, LocalTime.of(18, 0));
        if (deadline != null) {
            args.put("deadline", deadline.format(FORMATTER));
        }
        Integer priority = extractPriority(message);
        if (priority != null) {
            args.put("priority", priority);
        }

        Map<String, Object> result = toolRegistry.execute("CHAT", context, "createTask", args);
        StringBuilder reply = new StringBuilder(text(result, "message", "任务已创建"));
        if (result.get("taskNo") != null) {
            reply.append("，任务编号 ").append(result.get("taskNo"));
        }
        return reply.append("。").toString();
    }

    private String queryTask(String message, ToolContext context) {
        Map<String, Object> args = new LinkedHashMap<>();
        String keyword = extractKeyword(message);
        if (StringUtils.hasText(keyword)) {
            args.put("keyword", keyword);
        }
        Integer status = extractTaskStatus(message);
        if (status != null) {
            args.put("status", status);
        }

        Map<String, Object> result = toolRegistry.execute("CHAT", context, "queryTask", args);
        Object raw = result.get("tasks");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return "没有查询到符合条件的任务。";
        }
        StringBuilder reply = new StringBuilder("共查询到 ")
                .append(result.getOrDefault("total", list.size())).append(" 条任务：");
        int index = 1;
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> row)) {
                continue;
            }
            reply.append("\n").append(index++).append(". ").append(row.get("title"))
                    .append("（").append(statusText(row.get("status")))
                    .append("，进度 ").append(row.get("progress") == null ? 0 : row.get("progress")).append("%）");
            if (row.get("assigneeName") != null) {
                reply.append("，负责人 ").append(row.get("assigneeName"));
            }
            if (row.get("deadline") != null) {
                reply.append("，截止 ").append(row.get("deadline"));
            }
        }
        return reply.toString();
    }

    private String extractTaskTitle(String message) {
        String text = TASK_VERB.matcher(message).replaceFirst("");
        text = text.replaceAll("^(请|帮我|麻烦|帮忙|给我|请你|我想|我要|需要)+", "");
        text = text.replaceAll("^(标题|任务名|名称)\\s*[是为：:]*\\s*", "");
        text = text.replaceAll("^(一个|一条|个|条|一项)", "");
        text = text.split("负责人|负责|指派给|分配给|截止|完成时间|优先级|描述|备注")[0];
        text = TIME_PREFIX.split(text, 2)[0];
        text = text.replaceAll("[，,。；;：:\\s]+$", "").trim();
        return text;
    }

    private String extractAssignee(String message) {
        for (Pattern pattern : new Pattern[] {ASSIGNEE_LABEL, ASSIGNEE_ASSIGN, ASSIGNEE_GIVE}) {
            Matcher matcher = pattern.matcher(message);
            if (matcher.find()) {
                return matcher.group(1).trim();
            }
        }
        return null;
    }

    private Integer extractPriority(String message) {
        if (containsAny(message, "高优先级", "紧急", "非常重要", "加急")) {
            return 2;
        }
        if (containsAny(message, "低优先级", "不急", "次要")) {
            return 0;
        }
        if (message.contains("中优先级")) {
            return 1;
        }
        return null;
    }

    private Integer extractTaskStatus(String message) {
        if (containsAny(message, "已完成", "完成的任务")) {
            return 2;
        }
        if (containsAny(message, "进行中", "正在做")) {
            return 1;
        }
        if (containsAny(message, "待开始", "未开始", "还没开始")) {
            return 0;
        }
        return null;
    }

    // ---------------- 日程 ----------------

    private String createSchedule(String message, ToolContext context) {
        String title = extractScheduleTitle(message);
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("title", title);

        LocalDateTime start = DateTextParser.parseDateTime(message, LocalTime.of(10, 0));
        if (start != null) {
            args.put("startTime", start.format(FORMATTER));
            args.put("endTime", start.plusHours(1).format(FORMATTER));
        }
        String location = extractLocation(message);
        if (StringUtils.hasText(location)) {
            args.put("location", location);
        }
        List<String> members = extractMembers(message);
        if (!members.isEmpty()) {
            args.put("memberNames", members);
        }
        args.put("scheduleType", message.contains("会议") ? 1 : 0);

        Map<String, Object> result = toolRegistry.execute("CHAT", context, "createSchedule", args);
        StringBuilder reply = new StringBuilder(text(result, "message", "日程已创建"));
        if (result.get("memberCount") != null) {
            reply.append("，参与人 ").append(result.get("memberCount")).append(" 人");
        }
        return reply.append("。").toString();
    }

    private String querySchedule(String message, ToolContext context) {
        Map<String, Object> args = new LinkedHashMap<>();
        LocalDate start = DateTextParser.parseDate(message);
        if (start == null && containsAny(message, "本周")) {
            start = LocalDate.now().with(java.time.DayOfWeek.MONDAY);
        }
        if (start != null) {
            args.put("startDate", start.toString());
        }

        Map<String, Object> result = toolRegistry.execute("CHAT", context, "querySchedule", args);
        Object raw = result.get("schedules");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return "该时间段没有查询到日程。";
        }
        StringBuilder reply = new StringBuilder("共查询到 ").append(list.size()).append(" 条日程：");
        int index = 1;
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> row)) {
                continue;
            }
            reply.append("\n").append(index++).append(". ").append(row.get("title"))
                    .append("，").append(row.get("startTime")).append(" 至 ").append(row.get("endTime"));
            if (row.get("location") != null) {
                reply.append("，地点 ").append(row.get("location"));
            }
        }
        return reply.toString();
    }

    private String extractScheduleTitle(String message) {
        String text = SCHEDULE_VERB.matcher(message).replaceFirst("");
        text = text.replaceAll("^(请|帮我|麻烦|帮忙|给我|请你|我想|我要|需要)+", "");
        text = TIME_PREFIX.split(text, 2)[0];
        text = text.replaceAll("在[^，,。；;\\s]{1,20}?(?:开会|开个会|会议|讨论|进行).*$", "");
        text = text.replaceAll("[，,。；;：:\\s]+$", "").trim();
        if (!StringUtils.hasText(text)) {
            text = message.contains("会议") ? "会议" : "日程";
        }
        return text;
    }

    private String extractLocation(String message) {
        for (Pattern pattern : new Pattern[] {LOCATION_LABEL, LOCATION_IN}) {
            Matcher matcher = pattern.matcher(message);
            if (matcher.find()) {
                return matcher.group(1).trim();
            }
        }
        return null;
    }

    private List<String> extractMembers(String message) {
        for (Pattern pattern : new Pattern[] {MEMBER_LABEL, MEMBER_INVITE, MEMBER_WITH}) {
            Matcher matcher = pattern.matcher(message);
            if (!matcher.find()) {
                continue;
            }
            List<String> members = new ArrayList<>();
            for (String token : matcher.group(1).split("[、，,和\\s]+")) {
                String name = token.replaceAll("(一起|开会|会议)$", "").trim();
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

    // ---------------- 文件 / 员工 / 通知 ----------------

    private String summarizeFile(String message, ToolContext context) {
        String keyword = extractKeywordWithQuotes(message, "文件", "文档", "摘要", "总结", "概括", "提炼");
        if (!StringUtils.hasText(keyword)) {
            return "请提供要总结的文件名，例如：帮我总结文件「需求说明.docx」。";
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("keyword", keyword);
        Map<String, Object> result = toolRegistry.execute("CHAT", context, "summarizeFile", args);
        return text(result, "summary", "摘要已生成");
    }

    private String searchFile(String message, ToolContext context) {
        String keyword = extractKeywordWithQuotes(message, "文件", "文档", "搜索", "查找", "找", "有没有", "列出");
        Map<String, Object> args = new LinkedHashMap<>();
        if (StringUtils.hasText(keyword)) {
            args.put("keyword", keyword);
        }
        Map<String, Object> result = toolRegistry.execute("CHAT", context, "searchFile", args);
        Object raw = result.get("files");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return "未找到匹配的文件。";
        }
        StringBuilder reply = new StringBuilder("共找到 ").append(list.size()).append(" 个文件：");
        int index = 1;
        for (Object item : list) {
            if (item instanceof Map<?, ?> row) {
                reply.append("\n").append(index++).append(". ").append(row.get("fileName"));
            }
        }
        return reply.toString();
    }

    private String searchEmployee(String message, ToolContext context) {
        String keyword = extractKeywordWithQuotes(message, "员工", "同事", "人员", "查询", "查一下", "查", "搜索", "找",
                "信息", "部门", "是谁");
        if (!StringUtils.hasText(keyword)) {
            return "请告诉我员工姓名，例如：查一下员工张三。";
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("keyword", keyword);
        Map<String, Object> result = toolRegistry.execute("CHAT", context, "searchEmployee", args);
        Object raw = result.get("employees");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return "未找到匹配的员工。";
        }
        StringBuilder reply = new StringBuilder("共找到 ").append(list.size()).append(" 名员工：");
        int index = 1;
        for (Object item : list) {
            if (item instanceof Map<?, ?> row) {
                reply.append("\n").append(index++).append(". ").append(row.get("realName"));
                if (row.get("deptName") != null) {
                    reply.append("（").append(row.get("deptName")).append("）");
                }
            }
        }
        return reply.toString();
    }

    private String sendNotification(String message, ToolContext context) {
        Map<String, Object> args = new LinkedHashMap<>();
        Matcher quoted = QUOTED.matcher(message);
        args.put("title", quoted.find() ? quoted.group(1).trim() : "办公通知");
        args.put("content", message);
        List<String> receivers = extractReceivers(message);
        if (!receivers.isEmpty()) {
            args.put("receiverNames", receivers);
        }
        Map<String, Object> result = toolRegistry.execute("CHAT", context, "sendNotification", args);
        return text(result, "message", "通知已发送") + "（敏感操作，执行引擎接入后将改为人工确认后发送）。";
    }

    private List<String> extractReceivers(String message) {
        for (Pattern pattern : new Pattern[] {NOTIFY_LEAD, NOTIFY_TO, NOTIFY_GIVE}) {
            Matcher matcher = pattern.matcher(message);
            if (matcher.find()) {
                List<String> names = new ArrayList<>();
                for (String token : matcher.group(1).split("[、，,]+")) {
                    if (token.length() >= 2 && token.length() <= 4) {
                        names.add(token);
                    }
                }
                if (!names.isEmpty()) {
                    return names;
                }
            }
        }
        return List.of();
    }

    // ---------------- 兜底 ----------------

    private String capabilityHint() {
        return "当前处于离线规则引擎模式（未配置模型密钥），我可以帮你：\n"
                + "1. 创建 / 查询任务，如「帮我创建任务 项目评审 负责人张三 本周五截止」；\n"
                + "2. 创建 / 查询日程，如「安排一个项目评审会议 明天下午3点 地点3楼会议室」；\n"
                + "3. 搜索文件或生成摘要，如「帮我总结文件 需求说明.docx」；\n"
                + "4. 查询员工，如「查一下员工张三」；\n"
                + "5. 发送通知，如「通知张三 明天上午10点开会」。\n"
                + "配置 AI_API_KEY 后将自动切换为自然语言对话模式。";
    }

    private String approvalHint() {
        return "我可以帮你提交审批申请（任务 / 请假 / 文件发布），例如「提交请假申请 明天到后天 家中有事」；"
                + "审批通过或驳回需要由审批人在「待我审批」中人工处理，我不能代替审批。";
    }

    // ---------------- 审批意图（W6.1.5） ----------------

    private boolean isSubmitApproval(String text) {
        return containsAny(text, "请假", "提交审批", "发起审批", "申请审批", "报销申请")
                || (text.contains("申请") && containsAny(text, "提交", "发起", "请假"));
    }

    private boolean isQueryApproval(String text) {
        return containsAny(text, "我的申请", "审批记录", "审批进度", "审批状态", "审批列表");
    }

    private String submitApproval(String text, ToolContext context) {
        String processType = "TASK";
        String title;
        if (text.contains("请假")) {
            processType = "LEAVE";
            title = "请假申请";
        } else if (text.contains("文件") || text.contains("发布")) {
            processType = "FILE_PUBLISH";
            title = "文件发布申请";
        } else {
            title = text.length() > 30 ? text.substring(0, 30) : text;
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("processType", processType);
        args.put("title", title);
        args.put("content", text);
        Map<String, Object> result = toolRegistry.execute("CHAT", context, "submitApproval", args);
        return String.valueOf(result.getOrDefault("message", "审批申请已提交"));
    }

    private String queryApproval(ToolContext context) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("pageSize", 5);
        Map<String, Object> result = toolRegistry.execute("CHAT", context, "queryMyApprovals", args);
        Object items = result.get("approvals");
        if (items instanceof List<?> list && !list.isEmpty()) {
            StringBuilder builder = new StringBuilder("你的审批申请：");
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    builder.append("\n- ").append(map.get("approvalNo")).append("｜")
                            .append(map.get("title")).append("｜状态 ").append(map.get("status"));
                }
            }
            return builder.toString();
        }
        return String.valueOf(result.getOrDefault("message", "暂无审批申请"));
    }

    // ---------------- 工具方法 ----------------

    private String extractKeyword(String message) {
        Matcher quoted = QUOTED.matcher(message);
        if (quoted.find()) {
            return quoted.group(1).trim();
        }
        return message.replaceAll("(请|帮我|麻烦|帮忙|查询|查看|查一下|查|看看|列出|显示|我的|所有|全部|一下"
                + "|任务|待办|列表|有哪些|什么|状态|进度|已完成|未完成|进行中|待开始|未开始|吗|呢|？|\\?|。|，|,|\\s)",
                "").trim();
    }

    private String extractKeywordWithQuotes(String message, String... noise) {
        Matcher quoted = QUOTED.matcher(message);
        if (quoted.find()) {
            return quoted.group(1).trim();
        }
        StringBuilder pattern = new StringBuilder("(请|帮我|麻烦|帮忙|一下|的|吗|呢|？|\\?|。|，|,|\\s");
        for (String word : noise) {
            pattern.append("|").append(Pattern.quote(word));
        }
        return message.replaceAll(pattern.append(")").toString(), "").trim();
    }

    private String text(Map<String, Object> result, String key, String fallback) {
        Object value = result.get(key);
        return value == null ? fallback : String.valueOf(value);
    }

    private String statusText(Object status) {
        if (status == null) {
            return "未知";
        }
        return switch (String.valueOf(status)) {
            case "0" -> "待开始";
            case "1" -> "进行中";
            case "2" -> "已完成";
            case "3" -> "已取消";
            default -> "未知";
        };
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
