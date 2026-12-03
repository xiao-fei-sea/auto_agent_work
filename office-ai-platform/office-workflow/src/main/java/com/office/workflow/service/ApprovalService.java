package com.office.workflow.service;

import com.office.common.result.PageResult;
import com.office.workflow.dto.ApprovalHandleDTO;
import com.office.workflow.dto.ApprovalSubmitDTO;
import com.office.workflow.vo.ApprovalVO;

/**
 * 审批服务（W6.1.3）。
 *
 * <p>审批单落 {@code approval_record}，流程流转交给 Flowable；
 * 提交人、审批人身份均来自可信认证上下文，AI 只能发起申请，不能代为审批。</p>
 */
public interface ApprovalService {

    /** 提交审批申请：启动流程实例并落库审批单 */
    ApprovalVO submit(ApprovalSubmitDTO dto);

    /** 我的申请分页，可按状态筛选 */
    PageResult<ApprovalVO> my(long pageNum, long pageSize, String status);

    /** 待我审批分页（当前审批人为我且流程进行中） */
    PageResult<ApprovalVO> todo(long pageNum, long pageSize);

    /** 我已处理的审批分页 */
    PageResult<ApprovalVO> done(long pageNum, long pageSize);

    /** 审批详情：申请人、审批人或超级管理员可见 */
    ApprovalVO detail(Long id);

    /** 审批通过：完成 Flowable 任务并把审批单置为 APPROVED */
    ApprovalVO approve(Long id, ApprovalHandleDTO dto);

    /** 审批驳回：完成 Flowable 任务并把审批单置为 REJECTED */
    ApprovalVO reject(Long id, ApprovalHandleDTO dto);
}
