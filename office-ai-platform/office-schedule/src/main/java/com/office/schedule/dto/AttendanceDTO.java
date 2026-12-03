package com.office.schedule.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import lombok.Data;

/**
 * 参与状态更新参数（PUT /api/schedule/{id}/attendance，W2.3.3）。
 */
@Data
public class AttendanceDTO {

    /** 0 未响应 1 参加 2 不参加 */
    @NotNull(message = "参与状态不能为空")
    @Min(value = 0, message = "参与状态取值 0-2")
    @Max(value = 2, message = "参与状态取值 0-2")
    private Integer attendanceStatus;
}
