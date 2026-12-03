package com.office.task.service;

import java.util.List;

import com.office.common.result.PageResult;
import com.office.task.dto.TaskAssignDTO;
import com.office.task.dto.TaskCommentDTO;
import com.office.task.dto.TaskDTO;
import com.office.task.dto.TaskQueryDTO;
import com.office.task.dto.TaskStatusDTO;
import com.office.task.vo.TaskCommentVO;
import com.office.task.vo.TaskCreatedVO;
import com.office.task.vo.TaskRecordVO;
import com.office.task.vo.TaskVO;

/**
 * 任务服务（W2.2）。
 */
public interface TaskService {

    /** 任务分页查询：多条件筛选 + 数据权限（超管全量，其余本部门/本人相关） */
    PageResult<TaskVO> page(TaskQueryDTO query);

    /** 任务详情：含操作记录与评论 */
    TaskVO detail(Long id);

    /** 创建任务：生成 task_no，写入创建记录 */
    TaskCreatedVO create(TaskDTO dto);

    /** 修改任务：仅变更传入字段，写入变更记录 */
    void update(TaskDTO dto);

    /** 分配任务：校验被分配人部门范围，写入分配记录 */
    void assign(TaskAssignDTO dto);

    /** 状态流转与进度更新：0 待开始 → 1 进行中 → 2 已完成，任意未完成状态可 → 3 已取消 */
    void updateStatus(Long id, TaskStatusDTO dto);

    /** 删除任务（逻辑删除） */
    void delete(Long id);

    /** 添加评论 */
    void comment(Long id, TaskCommentDTO dto);

    /** 任务操作记录 */
    List<TaskRecordVO> records(Long id);

    /** 任务评论列表 */
    List<TaskCommentVO> comments(Long id);

    /**
     * 供 AI Agent 调用创建任务（W3 Function Calling 预留，W2.2.7）。
     *
     * <p>强制校验：调用人具备 {@code task:create} 权限，且被分配人在调用人部门范围内，
     * 防止模型输出越权创建任务。</p>
     *
     * @param dto                任务信息
     * @param agentExecutionId   关联的 Agent 执行记录 ID，可空
     * @return 新建任务信息
     */
    TaskCreatedVO createByAgent(TaskDTO dto, Long agentExecutionId);
}
