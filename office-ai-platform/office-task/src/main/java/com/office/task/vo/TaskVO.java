package com.office.task.vo;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 任务列表/详情响应（GET /api/task/page、GET /api/task/{id}，W2.2.1）。
 *
 * <p>records 与 comments 仅在详情接口返回，列表接口为 null。</p>
 */
@Data
public class TaskVO {

    private Long id;

    private String taskNo;

    private String title;

    private String description;

    private Long creatorId;

    private String creatorName;

    private Long assigneeId;

    private String assigneeName;

    private Long deptId;

    private String deptName;

    private Integer priority;

    private Integer status;

    private Integer progress;

    private LocalDateTime startTime;

    private LocalDateTime deadline;

    private Integer sourceType;

    private LocalDateTime createTime;

    /** 是否逾期：未完成且截止时间早于当前 */
    private Boolean overdue;

    private List<TaskRecordVO> records;

    private List<TaskCommentVO> comments;
}
