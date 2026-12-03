package com.office.schedule.service;

import java.time.LocalDate;
import java.util.List;

import com.office.schedule.dto.AttendanceDTO;
import com.office.schedule.dto.ScheduleDTO;
import com.office.schedule.vo.ScheduleVO;

/**
 * 日程服务（W2.3）。
 */
public interface ScheduleService {

    /**
     * 日历查询：按时间区间（重叠即命中）返回当前用户可见日程。
     *
     * @param viewType  month / week / day，仅用于前端语义，服务端按 startDate~endDate 查询
     * @param startDate 区间开始日期
     * @param endDate   区间结束日期
     */
    List<ScheduleVO> calendar(String viewType, LocalDate startDate, LocalDate endDate);

    /** 日程详情：含参与人与本人参与状态 */
    ScheduleVO detail(Long id);

    /** 创建日程：校验时间区间，批量写入参与人 */
    Long create(ScheduleDTO dto);

    /** 修改日程：仅创建人（或超管）可改，参与人全量覆盖 */
    void update(ScheduleDTO dto);

    /** 删除日程（逻辑删除）：仅创建人（或超管）可删 */
    void delete(Long id);

    /** 更新本人参与状态 */
    void updateAttendance(Long id, AttendanceDTO dto);
}
