package com.office.schedule.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * 日程新增/修改请求参数（W2.3.1）。
 */
@Data
public class ScheduleDTO {

    /** 修改时必填 */
    private Long id;

    @NotBlank(message = "日程标题不能为空")
    @Size(max = 200, message = "日程标题最长 200 字")
    private String title;

    private String content;

    @NotNull(message = "开始时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    @Size(max = 255, message = "地点最长 255 字")
    private String location;

    /** 类型：0 普通 1 会议 */
    private Integer scheduleType;

    /** 参与人 ID 集合，修改时为全量覆盖 */
    private List<Long> memberIds;
}
