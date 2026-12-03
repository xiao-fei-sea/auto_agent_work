package com.office.ai.support;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 中文自然语言日期解析（W3.3.3）。
 *
 * <p>离线规则引擎使用：支持「本周五」「下周一」「明天」「12月5日」
 * 「2026-12-05」以及「下午3点」「15:30」等常见表达，解析失败时回退默认值。</p>
 */
public final class DateTextParser {

    private static final Pattern FULL_DATE = Pattern.compile("(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})日?");

    private static final Pattern MONTH_DAY = Pattern.compile("(\\d{1,2})月(\\d{1,2})日?");

    private static final Pattern TIME = Pattern.compile("(上午|下午|晚上|中午)?\\s*(\\d{1,2})[:：点时](\\d{1,2})?分?");

    private static final Pattern WEEK_DAY = Pattern.compile("(本周|这周|下周|下星期|周|星期)([一二三四五六日天])");

    private static final String WEEK_CHARS = "一二三四五六日";

    private DateTextParser() {
    }

    /**
     * 解析截止时间：未识别日期时默认「明天 18:00」；未识别时间时默认 18:00。
     */
    public static LocalDateTime parseDeadline(String text) {
        LocalDateTime dateTime = parseDateTime(text, LocalTime.of(18, 0));
        LocalDateTime now = LocalDateTime.now();
        if (dateTime == null) {
            return LocalDate.now().plusDays(1).atTime(18, 0);
        }
        // 截止时间必须晚于当前时间
        while (!dateTime.isAfter(now)) {
            dateTime = dateTime.plusDays(1);
        }
        return dateTime;
    }

    /**
     * 解析开始时间：未识别日期默认明天，未识别时间默认 10:00。
     */
    public static LocalDateTime parseStart(String text) {
        LocalDateTime dateTime = parseDateTime(text, LocalTime.of(10, 0));
        if (dateTime == null) {
            return LocalDate.now().plusDays(1).atTime(10, 0);
        }
        return dateTime;
    }

    /**
     * 解析日程起止时间：开始默认明天 10:00，时长默认 1 小时。
     */
    public static LocalDateTime[] parseRange(String text) {
        LocalDateTime start = parseStart(text);
        return new LocalDateTime[] {start, start.plusHours(1)};
    }

    /**
     * 解析日期时间，未识别返回 null。
     */
    public static LocalDateTime parseDateTime(String text, LocalTime defaultTime) {
        if (text == null || text.isBlank()) {
            return null;
        }
        LocalDate date = parseDate(text);
        LocalTime time = parseTime(text);
        if (date == null && time == null) {
            return null;
        }
        LocalDate targetDate = date == null ? LocalDate.now().plusDays(1) : date;
        return targetDate.atTime(time == null ? defaultTime : time);
    }

    /**
     * 解析日期部分：「2026-12-05」「12月5日」「本周五」「明天」。
     */
    public static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher full = FULL_DATE.matcher(text);
        if (full.find()) {
            return LocalDate.of(Integer.parseInt(full.group(1)),
                    Integer.parseInt(full.group(2)), Integer.parseInt(full.group(3)));
        }
        Matcher monthDay = MONTH_DAY.matcher(text);
        if (monthDay.find()) {
            int month = Integer.parseInt(monthDay.group(1));
            int day = Integer.parseInt(monthDay.group(2));
            LocalDate candidate = LocalDate.of(LocalDate.now().getYear(), month, day);
            return candidate.isBefore(LocalDate.now()) ? candidate.plusYears(1) : candidate;
        }
        if (text.contains("大后天")) {
            return LocalDate.now().plusDays(3);
        }
        if (text.contains("后天")) {
            return LocalDate.now().plusDays(2);
        }
        if (text.contains("明天") || text.contains("明日")) {
            return LocalDate.now().plusDays(1);
        }
        if (text.contains("今天") || text.contains("今日")) {
            return LocalDate.now();
        }
        Matcher weekDay = WEEK_DAY.matcher(text);
        if (weekDay.find()) {
            boolean nextWeek = weekDay.group(1).startsWith("下");
            int target = WEEK_CHARS.indexOf(weekDay.group(2).charAt(0)) + 1;
            int targetValue = target == 7 ? 7 : target;
            LocalDate today = LocalDate.now();
            LocalDate monday = today.with(DayOfWeek.MONDAY);
            LocalDate date = monday.plusDays(targetValue - 1L);
            if (nextWeek) {
                date = date.plusWeeks(1);
            }
            if (date.isBefore(today) && !nextWeek) {
                date = date.plusWeeks(1);
            }
            return date;
        }
        return null;
    }

    /**
     * 解析时间部分：「下午3点」「15:30」「9:00」。
     */
    public static LocalTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher matcher = TIME.matcher(text);
        while (matcher.find()) {
            int hour = Integer.parseInt(matcher.group(2));
            int minute = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));
            String period = matcher.group(1);
            if (hour > 23 || minute > 59) {
                continue;
            }
            if (period != null && (period.equals("下午") || period.equals("晚上")) && hour < 12) {
                hour += 12;
            }
            if (period != null && period.equals("中午") && hour < 11) {
                hour += 12;
            }
            return LocalTime.of(hour, minute);
        }
        return null;
    }
}
