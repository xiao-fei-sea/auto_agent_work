package com.office.task.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import com.office.task.dto.TaskAssignDTO;
import com.office.task.dto.TaskCommentDTO;
import com.office.task.dto.TaskDTO;
import com.office.task.dto.TaskQueryDTO;
import com.office.task.dto.TaskStatusDTO;
import com.office.task.entity.TaskComment;
import com.office.task.entity.TaskInfo;
import com.office.task.entity.TaskRecord;
import com.office.task.mapper.TaskCommentMapper;
import com.office.task.mapper.TaskInfoMapper;
import com.office.task.mapper.TaskRecordMapper;
import com.office.task.service.TaskService;
import com.office.task.vo.TaskCommentVO;
import com.office.task.vo.TaskCreatedVO;
import com.office.task.vo.TaskRecordVO;
import com.office.task.vo.TaskVO;

import jakarta.annotation.Resource;

/**
 * 任务服务实现（W2.2）。
 *
 * <p>数据权限：超级管理员可见全部；其余用户仅可见「本部门任务 / 本人负责 / 本人创建」，
 * 越权访问详情返回 403。所有变更均写入 {@code task_record} 形成可追溯轨迹。</p>
 */
@Service
public class TaskServiceImpl implements TaskService {

    private static final int STATUS_PENDING = 0;
    private static final int STATUS_DOING = 1;
    private static final int STATUS_DONE = 2;
    private static final int STATUS_CANCELLED = 3;

    private static final int SOURCE_MANUAL = 0;
    private static final int SOURCE_AGENT = 1;

    private static final long MAX_PAGE_SIZE = 100L;

    private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource
    private TaskInfoMapper taskMapper;

    @Resource
    private TaskRecordMapper recordMapper;

    @Resource
    private TaskCommentMapper commentMapper;

    @Resource
    private SysUserMapper userMapper;

    @Resource
    private SysDeptMapper deptMapper;

    @Override
    public PageResult<TaskVO> page(TaskQueryDTO query) {
        long pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1L : query.getPageNum();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10L : Math.min(query.getPageSize(), MAX_PAGE_SIZE);

        LambdaQueryWrapper<TaskInfo> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getTitle())) {
            wrapper.like(TaskInfo::getTitle, query.getTitle().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(TaskInfo::getStatus, query.getStatus());
        }
        if (query.getPriority() != null) {
            wrapper.eq(TaskInfo::getPriority, query.getPriority());
        }
        if (query.getAssigneeId() != null) {
            wrapper.eq(TaskInfo::getAssigneeId, query.getAssigneeId());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(TaskInfo::getDeptId, query.getDeptId());
        }
        applyDateRange(wrapper, query.getStartDate(), query.getEndDate());
        applyDataScope(wrapper);
        wrapper.orderByDesc(TaskInfo::getCreateTime).orderByDesc(TaskInfo::getId);

        Page<TaskInfo> page = taskMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.of(page.getTotal(), pageNum, pageSize, toVOList(page.getRecords()));
    }

    @Override
    public TaskVO detail(Long id) {
        TaskInfo task = requireTask(id);
        checkVisible(task);

        TaskVO vo = toVOList(List.of(task)).get(0);
        vo.setRecords(records(id));
        vo.setComments(comments(id));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "任务管理", operation = "创建任务")
    public TaskCreatedVO create(TaskDTO dto) {
        return createInternal(dto, SOURCE_MANUAL, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskCreatedVO createByAgent(TaskDTO dto, Long agentExecutionId) {
        if (!SecurityUtils.hasPermission("task:create")) {
            throw new BusinessException(ResultCode.FORBIDDEN, "当前用户不具备创建任务权限");
        }
        return createInternal(dto, SOURCE_AGENT, agentExecutionId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "任务管理", operation = "更新任务")
    public void update(TaskDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "任务 ID 不能为空");
        }
        TaskInfo task = requireTask(dto.getId());
        checkVisible(task);

        LocalDateTime startTime = dto.getStartTime() != null ? dto.getStartTime() : task.getStartTime();
        if (startTime != null && !dto.getDeadline().isAfter(startTime)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "截止时间必须晚于开始时间");
        }

        List<String> changes = new ArrayList<>();
        if (!Objects.equals(task.getTitle(), dto.getTitle())) {
            changes.add("标题：" + task.getTitle() + " → " + dto.getTitle());
            task.setTitle(dto.getTitle());
        }
        if (dto.getDescription() != null) {
            task.setDescription(dto.getDescription());
        }
        if (dto.getPriority() != null) {
            changes.add("优先级：" + task.getPriority() + " → " + dto.getPriority());
            task.setPriority(dto.getPriority());
        }
        if (dto.getDeadline() != null) {
            changes.add("截止时间：" + task.getDeadline() + " → " + dto.getDeadline());
            task.setDeadline(dto.getDeadline());
        }
        if (dto.getStartTime() != null) {
            task.setStartTime(dto.getStartTime());
        }
        if (dto.getProgress() != null) {
            changes.add("进度：" + task.getProgress() + " → " + dto.getProgress());
            task.setProgress(dto.getProgress());
        }
        if (dto.getAssigneeId() != null && !Objects.equals(task.getAssigneeId(), dto.getAssigneeId())) {
            SysUser assignee = requireAssigneeInScope(dto.getAssigneeId());
            changes.add("负责人：" + task.getAssigneeId() + " → " + dto.getAssigneeId());
            task.setAssigneeId(assignee.getId());
            task.setDeptId(assignee.getDeptId());
        }
        taskMapper.updateById(task);
        record(task.getId(), "UPDATE", null, String.join("；", changes));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(TaskAssignDTO dto) {
        TaskInfo task = requireTask(dto.getTaskId());
        checkVisible(task);

        SysUser assignee = requireAssigneeInScope(dto.getAssigneeId());
        Long oldAssignee = task.getAssigneeId();
        task.setAssigneeId(assignee.getId());
        task.setDeptId(assignee.getDeptId());
        if (Integer.valueOf(STATUS_PENDING).equals(task.getStatus())) {
            task.setStatus(STATUS_DOING);
        }
        taskMapper.updateById(task);
        record(task.getId(), "ASSIGN", "负责人ID=" + oldAssignee, "负责人ID=" + assignee.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, TaskStatusDTO dto) {
        TaskInfo task = requireTask(id);
        checkVisible(task);

        int from = task.getStatus() == null ? STATUS_PENDING : task.getStatus();
        int to = dto.getStatus();
        if (!isTransitionAllowed(from, to)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不允许的状态流转：" + from + " → " + to);
        }

        task.setStatus(to);
        if (to == STATUS_DONE) {
            task.setProgress(100);
        } else if (dto.getProgress() != null) {
            task.setProgress(dto.getProgress());
        }
        taskMapper.updateById(task);
        record(id, "STATUS", "状态=" + from + "，进度=" + task.getProgress(), "状态=" + to);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "任务管理", operation = "删除任务")
    public void delete(Long id) {
        TaskInfo task = requireTask(id);
        checkVisible(task);
        taskMapper.deleteById(id);
        record(id, "DELETE", "状态=" + task.getStatus(), "已删除");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void comment(Long id, TaskCommentDTO dto) {
        TaskInfo task = requireTask(id);
        checkVisible(task);

        TaskComment comment = new TaskComment();
        comment.setTaskId(id);
        comment.setUserId(SecurityUtils.getUserId());
        comment.setContent(dto.getContent().trim());
        commentMapper.insert(comment);
        record(id, "COMMENT", null, dto.getContent().trim());
    }

    @Override
    public List<TaskRecordVO> records(Long id) {
        requireTask(id);
        List<TaskRecord> records = recordMapper.selectList(new LambdaQueryWrapper<TaskRecord>()
                .eq(TaskRecord::getTaskId, id)
                .orderByDesc(TaskRecord::getOperationTime)
                .orderByDesc(TaskRecord::getId));
        Map<Long, String> names = loadUserNames(records.stream().map(TaskRecord::getOperatorId).toList());
        return records.stream().map(r -> {
            TaskRecordVO vo = new TaskRecordVO();
            vo.setId(r.getId());
            vo.setOperatorId(r.getOperatorId());
            vo.setOperatorName(names.get(r.getOperatorId()));
            vo.setOperationType(r.getOperationType());
            vo.setOldValue(r.getOldValue());
            vo.setNewValue(r.getNewValue());
            vo.setOperationTime(r.getOperationTime());
            return vo;
        }).toList();
    }

    @Override
    public List<TaskCommentVO> comments(Long id) {
        requireTask(id);
        List<TaskComment> comments = commentMapper.selectList(new LambdaQueryWrapper<TaskComment>()
                .eq(TaskComment::getTaskId, id)
                .orderByAsc(TaskComment::getCreateTime)
                .orderByAsc(TaskComment::getId));
        Map<Long, String> names = loadUserNames(comments.stream().map(TaskComment::getUserId).toList());
        return comments.stream().map(c -> {
            TaskCommentVO vo = new TaskCommentVO();
            vo.setId(c.getId());
            vo.setUserId(c.getUserId());
            vo.setUserName(names.get(c.getUserId()));
            vo.setContent(c.getContent());
            vo.setCreateTime(c.getCreateTime());
            return vo;
        }).toList();
    }

    /** 创建任务内部实现：人工与 Agent 共用，sourceType 与执行记录 ID 由调用方决定 */
    private TaskCreatedVO createInternal(TaskDTO dto, int sourceType, Long agentExecutionId) {
        if (dto.getAssigneeId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "负责人不能为空");
        }
        SysUser assignee = requireAssigneeInScope(dto.getAssigneeId());
        if (dto.getStartTime() != null && !dto.getDeadline().isAfter(dto.getStartTime())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "截止时间必须晚于开始时间");
        }

        TaskInfo task = new TaskInfo();
        task.setTaskNo(generateTaskNo());
        task.setTitle(dto.getTitle().trim());
        task.setDescription(dto.getDescription());
        task.setCreatorId(SecurityUtils.getUserId());
        task.setAssigneeId(assignee.getId());
        task.setDeptId(assignee.getDeptId() != null ? assignee.getDeptId() : SecurityUtils.requireLogin().getDeptId());
        task.setPriority(dto.getPriority() == null ? 1 : dto.getPriority());
        task.setStatus(STATUS_PENDING);
        task.setProgress(0);
        task.setStartTime(dto.getStartTime());
        task.setDeadline(dto.getDeadline());
        task.setSourceType(sourceType);
        task.setAgentExecutionId(agentExecutionId);
        taskMapper.insert(task);

        record(task.getId(), "CREATE", null, "创建任务：" + task.getTitle()
                + (sourceType == SOURCE_AGENT ? "（AI 创建）" : ""));
        return new TaskCreatedVO(task.getId(), task.getTaskNo());
    }

    private void applyDateRange(LambdaQueryWrapper<TaskInfo> wrapper, LocalDate startDate, LocalDate endDate) {
        if (startDate != null) {
            wrapper.ge(TaskInfo::getDeadline, startDate.atStartOfDay());
        }
        if (endDate != null) {
            wrapper.le(TaskInfo::getDeadline, endDate.atTime(23, 59, 59));
        }
    }

    /** 数据权限：超管全量；其余本部门 / 本人负责 / 本人创建 */
    private void applyDataScope(LambdaQueryWrapper<TaskInfo> wrapper) {
        LoginUser user = SecurityUtils.requireLogin();
        if (isSuperAdmin(user)) {
            return;
        }
        Long deptId = user.getDeptId() != null ? user.getDeptId() : -1L;
        wrapper.and(w -> w.eq(TaskInfo::getDeptId, deptId)
                .or().eq(TaskInfo::getAssigneeId, user.getId())
                .or().eq(TaskInfo::getCreatorId, user.getId()));
    }

    private void checkVisible(TaskInfo task) {
        LoginUser user = SecurityUtils.requireLogin();
        if (isSuperAdmin(user)) {
            return;
        }
        boolean visible = Objects.equals(task.getDeptId(), user.getDeptId())
                || Objects.equals(task.getAssigneeId(), user.getId())
                || Objects.equals(task.getCreatorId(), user.getId());
        if (!visible) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问该任务");
        }
    }

    private boolean isSuperAdmin(LoginUser user) {
        return user.getRoles() != null && user.getRoles().contains("SUPER_ADMIN");
    }

    /** 校验负责人存在且在当前用户部门范围内（超管不受限） */
    private SysUser requireAssigneeInScope(Long assigneeId) {
        SysUser assignee = userMapper.selectById(assigneeId);
        if (assignee == null || !Integer.valueOf(1).equals(assignee.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "负责人不存在或已被禁用");
        }
        LoginUser user = SecurityUtils.requireLogin();
        if (!isSuperAdmin(user) && !Objects.equals(user.getDeptId(), assignee.getDeptId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能将任务分配给本部门成员");
        }
        return assignee;
    }

    private TaskInfo requireTask(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "任务 ID 不能为空");
        }
        TaskInfo task = taskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "任务不存在");
        }
        return task;
    }

    /** 状态流转规则：待开始→进行中/已取消；进行中→已完成/已取消；已完成与已取消为终态 */
    private boolean isTransitionAllowed(int from, int to) {
        if (from == to) {
            return true;
        }
        return switch (from) {
            case STATUS_PENDING -> to == STATUS_DOING || to == STATUS_CANCELLED;
            case STATUS_DOING -> to == STATUS_DONE || to == STATUS_CANCELLED;
            default -> false;
        };
    }

    private void record(Long taskId, String operationType, String oldValue, String newValue) {
        TaskRecord record = new TaskRecord();
        record.setTaskId(taskId);
        record.setOperatorId(SecurityUtils.getUserId());
        record.setOperationType(operationType);
        record.setOldValue(oldValue);
        record.setNewValue(newValue);
        record.setOperationTime(LocalDateTime.now());
        recordMapper.insert(record);
    }

    private String generateTaskNo() {
        return "TK" + LocalDateTime.now().format(NO_FORMATTER)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private Map<Long, String> loadUserNames(List<Long> userIds) {
        List<Long> ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        for (SysUser user : userMapper.selectBatchIds(ids)) {
            names.put(user.getId(), user.getRealName() != null ? user.getRealName() : user.getUsername());
        }
        return names;
    }

    /** 列表补齐创建人/负责人/部门名称（批量查询，避免 N+1） */
    private List<TaskVO> toVOList(List<TaskInfo> tasks) {
        List<TaskVO> list = new ArrayList<>();
        if (tasks.isEmpty()) {
            return list;
        }

        List<Long> userIds = new ArrayList<>();
        List<Long> deptIds = new ArrayList<>();
        for (TaskInfo task : tasks) {
            userIds.add(task.getCreatorId());
            userIds.add(task.getAssigneeId());
            deptIds.add(task.getDeptId());
        }
        Map<Long, String> userNames = loadUserNames(userIds);

        Map<Long, String> deptNames = new HashMap<>();
        List<Long> validDeptIds = deptIds.stream().filter(Objects::nonNull).distinct().toList();
        if (!validDeptIds.isEmpty()) {
            for (SysDept dept : deptMapper.selectBatchIds(validDeptIds)) {
                deptNames.put(dept.getId(), dept.getDeptName());
            }
        }

        LocalDateTime now = LocalDateTime.now();
        for (TaskInfo task : tasks) {
            TaskVO vo = new TaskVO();
            vo.setId(task.getId());
            vo.setTaskNo(task.getTaskNo());
            vo.setTitle(task.getTitle());
            vo.setDescription(task.getDescription());
            vo.setCreatorId(task.getCreatorId());
            vo.setCreatorName(userNames.get(task.getCreatorId()));
            vo.setAssigneeId(task.getAssigneeId());
            vo.setAssigneeName(userNames.get(task.getAssigneeId()));
            vo.setDeptId(task.getDeptId());
            vo.setDeptName(deptNames.get(task.getDeptId()));
            vo.setPriority(task.getPriority());
            vo.setStatus(task.getStatus());
            vo.setProgress(task.getProgress());
            vo.setStartTime(task.getStartTime());
            vo.setDeadline(task.getDeadline());
            vo.setSourceType(task.getSourceType());
            vo.setCreateTime(task.getCreateTime());
            vo.setOverdue(task.getDeadline() != null
                    && task.getDeadline().isBefore(now)
                    && !Integer.valueOf(STATUS_DONE).equals(task.getStatus())
                    && !Integer.valueOf(STATUS_CANCELLED).equals(task.getStatus()));
            list.add(vo);
        }
        return list;
    }
}
