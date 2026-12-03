package com.office.ai.tool;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.support.DateTextParser;
import com.office.schedule.dto.ScheduleDTO;
import com.office.schedule.service.ScheduleService;
import com.office.schedule.vo.ScheduleVO;
import com.office.system.entity.SysUser;

import jakarta.annotation.Resource;

/**
 * 日程工具集（W3.3.4）。
 *
 * <p>创建会议/日程前校验时间区间；参与人姓名由后端解析为真实用户，
 * 模型只负责描述需求。</p>
 */
@Component
public class ScheduleTools implements ToolProvider {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Resource
    private ScheduleService scheduleService;

    @Resource
    private EmployeeResolver employeeResolver;

    @OfficeTool(name = "createSchedule", group = "CALENDAR", permission = "schedule:create",
            description = "创建日程或会议。需要标题；可选开始/结束时间（支持“明天下午3点”）、地点、参与人姓名列表；scheduleType 1 表示会议")
    public Map<String, Object> createSchedule(
            @ToolParam(value = "title", description = "日程标题", required = true) String title,
            @ToolParam(value = "startTime", description = "开始时间，如 2026-12-05 10:00") String startTime,
            @ToolParam(value = "endTime", description = "结束时间，缺省为开始后 1 小时") String endTime,
            @ToolParam(value = "location", description = "地点") String location,
            @ToolParam(value = "memberNames", description = "参与人姓名列表") List<String> memberNames,
            @ToolParam(value = "scheduleType", description = "类型：0 普通 1 会议") Integer scheduleType,
            ToolContext context) {

        LocalDateTime start = StringUtils.hasText(startTime)
                ? DateTextParser.parseStart(startTime) : DateTextParser.parseStart(title);
        LocalDateTime end = StringUtils.hasText(endTime)
                ? DateTextParser.parseDateTime(endTime, start.toLocalTime().plusHours(1))
                : start.plusHours(1);
        if (!end.isAfter(start)) {
            end = start.plusHours(1);
        }

        List<Long> memberIds = new ArrayList<>();
        if (memberNames != null) {
            memberIds.addAll(employeeResolver.resolveIds(null, memberNames));
        }
        if (context.getUserId() != null && !memberIds.contains(context.getUserId())) {
            memberIds.add(context.getUserId());
        }

        ScheduleDTO dto = new ScheduleDTO();
        dto.setTitle(title.trim());
        dto.setStartTime(start);
        dto.setEndTime(end);
        dto.setLocation(location);
        dto.setContent(descriptionOf(location, memberNames));
        dto.setScheduleType(scheduleType == null ? 1 : scheduleType);
        dto.setMemberIds(memberIds);

        Long id = scheduleService.create(dto);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("scheduleId", id);
        result.put("title", title.trim());
        result.put("startTime", start.format(FORMATTER));
        result.put("endTime", end.format(FORMATTER));
        result.put("memberCount", memberIds.size());
        result.put("message", "日程「" + title.trim() + "」已创建，时间 " + start.format(FORMATTER)
                + " — " + end.format(FORMATTER));
        return result;
    }

    @OfficeTool(name = "querySchedule", group = "CALENDAR", permission = "schedule:list",
            description = "查询指定日期区间的日程，日期格式 yyyy-MM-dd；缺省为今天起 7 天")
    public Map<String, Object> querySchedule(
            @ToolParam(value = "startDate", description = "开始日期 yyyy-MM-dd") String startDate,
            @ToolParam(value = "endDate", description = "结束日期 yyyy-MM-dd") String endDate) {

        LocalDate start = parseDate(startDate, LocalDate.now());
        LocalDate end = parseDate(endDate, start.plusDays(7));
        List<ScheduleVO> schedules = scheduleService.calendar("month", start, end);

        List<Map<String, Object>> items = schedules.stream().map(item -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", item.getId());
            row.put("title", item.getTitle());
            row.put("startTime", item.getStartTime() == null ? null : item.getStartTime().format(FORMATTER));
            row.put("endTime", item.getEndTime() == null ? null : item.getEndTime().format(FORMATTER));
            row.put("location", item.getLocation());
            return row;
        }).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("total", items.size());
        result.put("schedules", items);
        result.put("message", items.isEmpty() ? "该时间段没有日程" : "共 " + items.size() + " 条日程");
        return result;
    }

    @OfficeTool(name = "cancelSchedule", group = "CALENDAR", permission = "schedule:delete",
            description = "取消（删除）指定日程，属于敏感操作，需要用户确认后执行", sensitive = true,
            confirmType = "CANCEL_SCHEDULE")
    public Map<String, Object> cancelSchedule(
            @ToolParam(value = "scheduleId", description = "日程 ID", required = true) Long scheduleId) {

        ScheduleVO detail = scheduleService.detail(scheduleId);
        scheduleService.delete(scheduleId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("scheduleId", scheduleId);
        result.put("title", detail.getTitle());
        result.put("message", "日程「" + detail.getTitle() + "」已取消");
        return result;
    }

    private LocalDate parseDate(String text, LocalDate defaultValue) {
        if (!StringUtils.hasText(text)) {
            return defaultValue;
        }
        LocalDate parsed = DateTextParser.parseDate(text);
        return parsed == null ? defaultValue : parsed;
    }

    private String descriptionOf(String location, List<String> memberNames) {
        StringBuilder builder = new StringBuilder("由 AI 助手创建");
        if (StringUtils.hasText(location)) {
            builder.append("，地点：").append(location);
        }
        if (memberNames != null && !memberNames.isEmpty()) {
            builder.append("，参与人：").append(String.join("、", memberNames));
        }
        return builder.toString();
    }
}
