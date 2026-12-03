package com.office.ai.tool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.entity.Notification;
import com.office.ai.mapper.NotificationMapper;
import com.office.system.entity.SysUser;

import jakarta.annotation.Resource;

/**
 * 通知工具（W3.3.4 / W4.3.6）。
 *
 * <p>发送通知属于敏感操作：工具层标记 {@code sensitive=true}，
 * 由执行引擎在 W5 阶段接入人工确认，确认通过后才真正落库。
 * 未在确认流程中的直调（如 W3 单轮对话）也会记录发送来源为 Agent。</p>
 */
@Component
public class NotificationTools implements ToolProvider {

    @Resource
    private NotificationMapper notificationMapper;

    @Resource
    private EmployeeResolver employeeResolver;

    @OfficeTool(name = "sendNotification", group = "NOTIFICATION", sensitive = true,
            confirmType = "SEND_NOTIFICATION",
            description = "向指定员工发送站内通知，需要标题与内容；可选接收人姓名列表，缺省发给当前用户")
    public Map<String, Object> sendNotification(
            @ToolParam(value = "title", description = "通知标题", required = true) String title,
            @ToolParam(value = "content", description = "通知内容", required = true) String content,
            @ToolParam(value = "receiverNames", description = "接收人姓名列表") List<String> receiverNames,
            @ToolParam(value = "notifyType", description = "通知类型：TASK / SCHEDULE / SYSTEM") String notifyType,
            ToolContext context) {

        List<Long> receiverIds = new ArrayList<>();
        if (receiverNames != null && !receiverNames.isEmpty()) {
            receiverIds.addAll(employeeResolver.resolveIds(null, receiverNames));
        }
        if (receiverIds.isEmpty() && context.getUserId() != null) {
            receiverIds.add(context.getUserId());
        }

        for (Long receiverId : receiverIds) {
            Notification notification = new Notification();
            notification.setReceiverId(receiverId);
            notification.setSenderId(context.getUserId() == null ? 0L : context.getUserId());
            notification.setTitle(title.trim());
            notification.setContent(content);
            notification.setNotifyType(StringUtils.hasText(notifyType) ? notifyType : "SYSTEM");
            notification.setIsRead(0);
            notification.setSendSource(1);
            notificationMapper.insert(notification);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("receiverCount", receiverIds.size());
        result.put("title", title.trim());
        result.put("message", "已向 " + receiverIds.size() + " 人发送通知「" + title.trim() + "」");
        return result;
    }

    /** 接收人姓名（用于确认内容展示） */
    public List<String> receiverNames(List<Long> receiverIds) {
        return receiverIds.stream()
                .map(id -> {
                    SysUser user = employeeResolver.resolve(id, null);
                    return user.getRealName();
                })
                .toList();
    }
}
