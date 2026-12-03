package com.office.task.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import lombok.Data;

/**
 * 任务状态/进度更新参数（PUT /api/task/{id}/status，W2.2.4）。
 */
@Data
public class TaskStatusDTO {

    /** 0 待开始 1 进行中 2 已完成 3 已取消 */
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态取值 0-3")
    @Max(value = 3, message = "状态取值 0-3")
    private Integer status;

    /** 完成进度 0-100，可空 */
    @Min(value = 0, message = "进度取值 0-100")
    @Max(value = 100, message = "进度取值 0-100")
    private Integer progress;
}
