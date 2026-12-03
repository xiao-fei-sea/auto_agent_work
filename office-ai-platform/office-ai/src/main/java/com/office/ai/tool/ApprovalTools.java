package com.office.ai.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.common.result.PageResult;
import com.office.workflow.dto.ApprovalSubmitDTO;
import com.office.workflow.service.ApprovalService;
import com.office.workflow.vo.ApprovalVO;

import jakarta.annotation.Resource;

/**
 * 审批工具（W6.1.5）。
 *
 * <p>AI 仅能发起审批申请与查询自己的申请，<b>不提供审批通过/驳回工具</b>，
 * 审批动作只能由真实审批人在审批页面完成，避免模型越权代替人工决策。</p>
 */
@Component
public class ApprovalTools implements ToolProvider {

    @Resource
    private ApprovalService approvalService;

    @OfficeTool(name = "submitApproval", group = "APPROVAL", permission = "approval:submit",
            description = "提交审批申请，支持任务审批(TASK)、请假审批(LEAVE)、文件发布审批(FILE_PUBLISH)；"
                    + "仅创建申请，审批由部门负责人处理")
    public Map<String, Object> submitApproval(
            @ToolParam(value = "processType", description = "流程类型：TASK / LEAVE / FILE_PUBLISH", required = true)
            String processType,
            @ToolParam(value = "title", description = "申请标题", required = true) String title,
            @ToolParam(value = "content", description = "申请说明") String content,
            ToolContext context) {

        ApprovalSubmitDTO dto = new ApprovalSubmitDTO();
        dto.setProcessType(processType.trim().toUpperCase());
        dto.setTitle(title.trim());
        dto.setContent(content);
        ApprovalVO vo = approvalService.submit(dto);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("approvalId", vo.getId());
        result.put("approvalNo", vo.getApprovalNo());
        result.put("status", vo.getStatus());
        result.put("approverName", vo.getCurrentApproverName());
        result.put("message", "审批申请已提交（编号 " + vo.getApprovalNo() + "），当前审批人："
                + (StringUtils.hasText(vo.getCurrentApproverName()) ? vo.getCurrentApproverName() : "部门负责人"));
        return result;
    }

    @OfficeTool(name = "queryMyApprovals", group = "APPROVAL", permission = "approval:list",
            description = "查询我提交的审批申请，可按状态过滤")
    public Map<String, Object> queryMyApprovals(
            @ToolParam(value = "status", description = "状态过滤：RUNNING 审批中 / APPROVED 已通过 / REJECTED 已驳回")
            String status,
            @ToolParam(value = "pageSize", description = "返回条数，默认 5") Integer pageSize,
            ToolContext context) {

        long size = pageSize == null || pageSize < 1 ? 5L : Math.min(pageSize, 20L);
        PageResult<ApprovalVO> page = approvalService.my(1L, size, status);
        List<Map<String, Object>> items = page.getList().stream().map(vo -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("approvalNo", vo.getApprovalNo());
            item.put("processType", vo.getProcessType());
            item.put("title", vo.getTitle());
            item.put("status", vo.getStatus());
            item.put("approverName", vo.getCurrentApproverName());
            item.put("applyTime", vo.getApplyTime());
            return item;
        }).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("total", page.getTotal());
        result.put("approvals", items);
        result.put("message", items.isEmpty() ? "暂无审批申请" : "共 " + page.getTotal() + " 条审批申请");
        return result;
    }
}
