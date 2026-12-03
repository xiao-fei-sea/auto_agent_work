package com.office.workflow.service.impl;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.office.common.annotation.OperationLog;
import com.office.common.exception.BusinessException;
import com.office.common.result.PageResult;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;
import com.office.system.entity.SysDept;
import com.office.system.entity.SysUser;
import com.office.system.mapper.SysDeptMapper;
import com.office.system.mapper.SysUserMapper;
import com.office.workflow.dto.ApprovalHandleDTO;
import com.office.workflow.dto.ApprovalSubmitDTO;
import com.office.workflow.entity.ApprovalRecord;
import com.office.workflow.mapper.ApprovalRecordMapper;
import com.office.workflow.service.ApprovalService;
import com.office.workflow.vo.ApprovalVO;

import jakarta.annotation.Resource;

/**
 * 审批服务实现（W6.1.3）。
 *
 * <p>审批人规则：申请人所在部门负责人；部门未设置负责人或负责人为本人时，回退到系统管理员 admin。
 * 审批处理只允许当前审批人（或超级管理员）操作，AI 工具仅能调用提交与查询，不能代为审批。</p>
 */
@Service
public class ApprovalServiceImpl implements ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalServiceImpl.class);

    private static final String STATUS_RUNNING = "RUNNING";
    private static final String STATUS_APPROVED = "APPROVED";
    private static final String STATUS_REJECTED = "REJECTED";

    /** 流程类型 → BPMN 流程定义 key */
    private static final Map<String, String> PROCESS_KEYS = Map.of(
            "TASK", "taskApproval",
            "LEAVE", "leaveApproval",
            "FILE_PUBLISH", "filePublishApproval");

    private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Resource
    private RuntimeService runtimeService;

    @Resource
    private TaskService taskService;

    @Resource
    private ApprovalRecordMapper recordMapper;

    @Resource
    private SysDeptMapper deptMapper;

    @Resource
    private SysUserMapper userMapper;

    @Override
    @OperationLog(module = "审批管理", operation = "提交审批")
    public ApprovalVO submit(ApprovalSubmitDTO dto) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        String processKey = PROCESS_KEYS.get(dto.getProcessType());
        if (processKey == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不支持的流程类型：" + dto.getProcessType());
        }
        Long approverId = resolveApprover(loginUser);
        String approvalNo = "AP" + LocalDateTime.now().format(NO_FORMATTER)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));

        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("applicantId", loginUser.getId());
        variables.put("approverId", String.valueOf(approverId));
        variables.put("title", dto.getTitle());
        ProcessInstance instance = runtimeService.startProcessInstanceByKey(processKey, approvalNo, variables);

        ApprovalRecord record = new ApprovalRecord();
        record.setApprovalNo(approvalNo);
        record.setProcessType(dto.getProcessType());
        record.setProcessInstanceId(instance.getId());
        record.setTitle(dto.getTitle());
        record.setContent(dto.getContent());
        record.setFormData(toJson(dto.getFormData()));
        record.setApplicantId(loginUser.getId());
        record.setCurrentApproverId(approverId);
        record.setStatus(STATUS_RUNNING);
        record.setApplyTime(LocalDateTime.now());
        recordMapper.insert(record);

        log.info("用户 {} 提交审批 {}（{}），流程实例 {}，审批人 {}",
                loginUser.getUsername(), approvalNo, dto.getProcessType(), instance.getId(), approverId);
        return toVO(record);
    }

    @Override
    public PageResult<ApprovalVO> my(long pageNum, long pageSize, String status) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        LambdaQueryWrapper<ApprovalRecord> wrapper = new LambdaQueryWrapper<ApprovalRecord>()
                .eq(ApprovalRecord::getApplicantId, loginUser.getId());
        if (StringUtils.hasText(status)) {
            wrapper.eq(ApprovalRecord::getStatus, status.trim().toUpperCase());
        }
        return page(pageNum, pageSize, wrapper);
    }

    @Override
    public PageResult<ApprovalVO> todo(long pageNum, long pageSize) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        LambdaQueryWrapper<ApprovalRecord> wrapper = new LambdaQueryWrapper<ApprovalRecord>()
                .eq(ApprovalRecord::getCurrentApproverId, loginUser.getId())
                .eq(ApprovalRecord::getStatus, STATUS_RUNNING);
        return page(pageNum, pageSize, wrapper);
    }

    @Override
    public PageResult<ApprovalVO> done(long pageNum, long pageSize) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        LambdaQueryWrapper<ApprovalRecord> wrapper = new LambdaQueryWrapper<ApprovalRecord>()
                .eq(ApprovalRecord::getCurrentApproverId, loginUser.getId())
                .in(ApprovalRecord::getStatus, STATUS_APPROVED, STATUS_REJECTED);
        return page(pageNum, pageSize, wrapper);
    }

    @Override
    public ApprovalVO detail(Long id) {
        return toVO(requireVisible(id));
    }

    @Override
    @OperationLog(module = "审批管理", operation = "通过审批")
    public ApprovalVO approve(Long id, ApprovalHandleDTO dto) {
        return handle(id, dto, true);
    }

    @Override
    @OperationLog(module = "审批管理", operation = "驳回审批")
    public ApprovalVO reject(Long id, ApprovalHandleDTO dto) {
        return handle(id, dto, false);
    }

    // ---------------- 内部实现 ----------------

    private ApprovalVO handle(Long id, ApprovalHandleDTO dto, boolean approved) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        ApprovalRecord record = recordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "审批单不存在");
        }
        if (!STATUS_RUNNING.equals(record.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该审批已结束，不能重复处理");
        }
        boolean superAdmin = loginUser.getRoles() != null && loginUser.getRoles().contains("SUPER_ADMIN");
        if (!superAdmin && !loginUser.getId().equals(record.getCurrentApproverId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有当前审批人才能处理该审批");
        }
        Task task = taskService.createTaskQuery()
                .processInstanceId(record.getProcessInstanceId())
                .singleResult();
        if (task == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "流程没有待处理任务，可能已被处理");
        }

        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("approved", approved);
        variables.put("remark", dto == null || dto.getRemark() == null ? "" : dto.getRemark());
        taskService.complete(task.getId(), variables);

        record.setStatus(approved ? STATUS_APPROVED : STATUS_REJECTED);
        record.setResult(dto == null ? null : dto.getRemark());
        record.setFinishTime(LocalDateTime.now());
        recordMapper.updateById(record);
        log.info("用户 {} {} 审批 {}", loginUser.getUsername(), approved ? "通过" : "驳回", record.getApprovalNo());
        return toVO(record);
    }

    private PageResult<ApprovalVO> page(long pageNum, long pageSize, LambdaQueryWrapper<ApprovalRecord> wrapper) {
        long current = pageNum < 1 ? 1L : pageNum;
        long size = pageSize < 1 ? 10L : Math.min(pageSize, 100L);
        wrapper.orderByDesc(ApprovalRecord::getCreateTime).orderByDesc(ApprovalRecord::getId);
        Page<ApprovalRecord> page = recordMapper.selectPage(new Page<>(current, size), wrapper);
        return PageResult.of(page.getTotal(), current, size, page.getRecords().stream().map(this::toVO).toList());
    }

    /** 审批人：部门负责人 → 系统管理员 admin → 申请人本人（单人环境兜底） */
    private Long resolveApprover(LoginUser loginUser) {
        if (loginUser.getDeptId() != null) {
            SysDept dept = deptMapper.selectById(loginUser.getDeptId());
            if (dept != null && dept.getLeaderId() != null && !dept.getLeaderId().equals(loginUser.getId())) {
                return dept.getLeaderId();
            }
        }
        SysUser admin = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, "admin")
                .last("LIMIT 1"));
        return admin == null ? loginUser.getId() : admin.getId();
    }

    private ApprovalRecord requireVisible(Long id) {
        ApprovalRecord record = id == null ? null : recordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "审批单不存在");
        }
        LoginUser loginUser = SecurityUtils.requireLogin();
        boolean superAdmin = loginUser.getRoles() != null && loginUser.getRoles().contains("SUPER_ADMIN");
        if (!superAdmin && !loginUser.getId().equals(record.getApplicantId())
                && !loginUser.getId().equals(record.getCurrentApproverId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该审批单");
        }
        return record;
    }

    private ApprovalVO toVO(ApprovalRecord record) {
        ApprovalVO vo = new ApprovalVO();
        vo.setId(record.getId());
        vo.setApprovalNo(record.getApprovalNo());
        vo.setProcessType(record.getProcessType());
        vo.setProcessInstanceId(record.getProcessInstanceId());
        vo.setTitle(record.getTitle());
        vo.setContent(record.getContent());
        vo.setFormData(toMap(record.getFormData()));
        vo.setApplicantId(record.getApplicantId());
        vo.setApplicantName(realName(record.getApplicantId()));
        vo.setCurrentApproverId(record.getCurrentApproverId());
        vo.setCurrentApproverName(realName(record.getCurrentApproverId()));
        vo.setStatus(record.getStatus());
        vo.setResult(record.getResult());
        vo.setApplyTime(record.getApplyTime());
        vo.setFinishTime(record.getFinishTime());
        return vo;
    }

    private String realName(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getRealName();
    }

    private String toJson(Map<String, Object> formData) {
        if (formData == null || formData.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(formData);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单数据格式非法");
        }
    }

    private Map<String, Object> toMap(String json) {
        if (!StringUtils.hasText(json)) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }
}
