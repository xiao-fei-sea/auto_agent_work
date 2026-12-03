package com.office.schedule.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.Result;
import com.office.schedule.dto.AttendanceDTO;
import com.office.schedule.dto.ScheduleDTO;
import com.office.schedule.service.ScheduleService;
import com.office.schedule.vo.ScheduleVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 日程管理接口（W2.3）。
 */
@Tag(name = "日程管理")
@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {

    @Resource
    private ScheduleService scheduleService;

    @Operation(summary = "日历查询", description = "month/week/day 视图区间查询，返回当前用户可见日程；需 schedule:list")
    @GetMapping("/calendar")
    @PreAuthorize("hasPermission('schedule:list')")
    public Result<List<ScheduleVO>> calendar(
            @RequestParam(required = false) String viewType,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate startDate,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate endDate) {
        return Result.success(scheduleService.calendar(viewType, startDate, endDate));
    }

    @Operation(summary = "日程详情", description = "含参与人与本人参与状态；需 schedule:list")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission('schedule:list')")
    public Result<ScheduleVO> detail(@PathVariable Long id) {
        return Result.success(scheduleService.detail(id));
    }

    @Operation(summary = "创建日程", description = "校验时间区间并批量写入参与人；需 schedule:create")
    @PostMapping("/create")
    @PreAuthorize("hasPermission('schedule:create')")
    public Result<Long> create(@RequestBody @Valid ScheduleDTO dto) {
        return Result.success("创建成功", scheduleService.create(dto));
    }

    @Operation(summary = "修改日程", description = "仅创建人可改；需 schedule:update")
    @PutMapping("/update")
    @PreAuthorize("hasPermission('schedule:update')")
    public Result<Void> update(@RequestBody @Valid ScheduleDTO dto) {
        scheduleService.update(dto);
        return Result.success("修改成功", null);
    }

    @Operation(summary = "删除日程", description = "仅创建人可删；需 schedule:delete")
    @DeleteMapping("/delete")
    @PreAuthorize("hasPermission('schedule:delete')")
    public Result<Void> delete(@RequestParam Long id) {
        scheduleService.delete(id);
        return Result.success("删除成功", null);
    }

    @Operation(summary = "更新参与状态", description = "0 未响应 1 参加 2 不参加；需 schedule:list")
    @PutMapping("/{id}/attendance")
    @PreAuthorize("hasPermission('schedule:list')")
    public Result<Void> updateAttendance(@PathVariable Long id, @RequestBody @Valid AttendanceDTO dto) {
        scheduleService.updateAttendance(id, dto);
        return Result.success("参与状态已更新", null);
    }
}
