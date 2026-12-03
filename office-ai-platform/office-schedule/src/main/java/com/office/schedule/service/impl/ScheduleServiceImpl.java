package com.office.schedule.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;
import com.office.schedule.dto.AttendanceDTO;
import com.office.schedule.dto.ScheduleDTO;
import com.office.schedule.entity.ScheduleInfo;
import com.office.schedule.entity.ScheduleMember;
import com.office.schedule.mapper.ScheduleInfoMapper;
import com.office.schedule.mapper.ScheduleMemberMapper;
import com.office.schedule.service.ScheduleService;
import com.office.schedule.vo.MemberVO;
import com.office.schedule.vo.ScheduleVO;
import com.office.system.entity.SysUser;
import com.office.system.mapper.SysUserMapper;

import jakarta.annotation.Resource;

/**
 * 日程服务实现（W2.3）。
 *
 * <p>可见范围：创建人 / 参与人 / 超级管理员；修改与删除仅创建人或超管。
 * 参与人写入前物理清理旧关联，避免 (schedule_id, user_id) 唯一键冲突。</p>
 */
@Service
public class ScheduleServiceImpl implements ScheduleService {

    @Resource
    private ScheduleInfoMapper scheduleMapper;

    @Resource
    private ScheduleMemberMapper memberMapper;

    @Resource
    private SysUserMapper userMapper;

    @Override
    public List<ScheduleVO> calendar(String viewType, LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "查询起止日期不能为空");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "结束日期不能早于开始日期");
        }

        LocalDateTime rangeStart = startDate.atStartOfDay();
        LocalDateTime rangeEnd = endDate.atTime(23, 59, 59);

        LambdaQueryWrapper<ScheduleInfo> wrapper = new LambdaQueryWrapper<ScheduleInfo>()
                .le(ScheduleInfo::getStartTime, rangeEnd)
                .ge(ScheduleInfo::getEndTime, rangeStart)
                .orderByAsc(ScheduleInfo::getStartTime);

        LoginUser user = SecurityUtils.requireLogin();
        if (!isSuperAdmin(user)) {
            Set<Long> mine = memberScheduleIds(user.getId());
            Long creatorId = user.getId();
            wrapper.and(w -> {
                w.eq(ScheduleInfo::getCreatorId, creatorId);
                if (!mine.isEmpty()) {
                    w.or().in(ScheduleInfo::getId, mine);
                }
            });
        }

        return toVOList(scheduleMapper.selectList(wrapper), user.getId());
    }

    @Override
    public ScheduleVO detail(Long id) {
        ScheduleInfo schedule = requireSchedule(id);
        checkVisible(schedule);

        LoginUser user = SecurityUtils.requireLogin();
        ScheduleVO vo = toVOList(List.of(schedule), user.getId()).get(0);

        List<ScheduleMember> members = memberMapper.selectList(new LambdaQueryWrapper<ScheduleMember>()
                .eq(ScheduleMember::getScheduleId, id));
        Map<Long, String> names = loadUserNames(members.stream().map(ScheduleMember::getUserId).toList());
        List<MemberVO> memberVOs = new ArrayList<>();
        for (ScheduleMember member : members) {
            MemberVO memberVO = new MemberVO();
            memberVO.setUserId(member.getUserId());
            memberVO.setUserName(names.get(member.getUserId()));
            memberVO.setAttendanceStatus(member.getAttendanceStatus());
            memberVOs.add(memberVO);
        }
        vo.setMembers(memberVOs);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(ScheduleDTO dto) {
        validateRange(dto.getStartTime(), dto.getEndTime());

        ScheduleInfo schedule = new ScheduleInfo();
        schedule.setTitle(dto.getTitle().trim());
        schedule.setContent(dto.getContent());
        schedule.setCreatorId(SecurityUtils.getUserId());
        schedule.setStartTime(dto.getStartTime());
        schedule.setEndTime(dto.getEndTime());
        schedule.setLocation(dto.getLocation());
        schedule.setScheduleType(dto.getScheduleType() == null ? 0 : dto.getScheduleType());
        schedule.setStatus(0);
        scheduleMapper.insert(schedule);

        replaceMembers(schedule.getId(), dto.getMemberIds());
        return schedule.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(ScheduleDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "日程 ID 不能为空");
        }
        ScheduleInfo schedule = requireSchedule(dto.getId());
        checkOwner(schedule);
        validateRange(dto.getStartTime(), dto.getEndTime());

        schedule.setTitle(dto.getTitle().trim());
        schedule.setContent(dto.getContent());
        schedule.setStartTime(dto.getStartTime());
        schedule.setEndTime(dto.getEndTime());
        schedule.setLocation(dto.getLocation());
        if (dto.getScheduleType() != null) {
            schedule.setScheduleType(dto.getScheduleType());
        }
        scheduleMapper.updateById(schedule);

        if (dto.getMemberIds() != null) {
            replaceMembers(schedule.getId(), dto.getMemberIds());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        ScheduleInfo schedule = requireSchedule(id);
        checkOwner(schedule);
        scheduleMapper.deleteById(id);
        memberMapper.deleteByScheduleIdPhysically(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAttendance(Long id, AttendanceDTO dto) {
        ScheduleInfo schedule = requireSchedule(id);
        checkVisible(schedule);

        Long userId = SecurityUtils.getUserId();
        ScheduleMember member = memberMapper.selectOne(new LambdaQueryWrapper<ScheduleMember>()
                .eq(ScheduleMember::getScheduleId, id)
                .eq(ScheduleMember::getUserId, userId));
        if (member == null) {
            member = new ScheduleMember();
            member.setScheduleId(id);
            member.setUserId(userId);
            member.setAttendanceStatus(dto.getAttendanceStatus());
            memberMapper.insert(member);
            return;
        }
        member.setAttendanceStatus(dto.getAttendanceStatus());
        memberMapper.updateById(member);
    }

    /** 全量覆盖参与人：物理清空后插入去重后的有效用户 */
    private void replaceMembers(Long scheduleId, List<Long> memberIds) {
        memberMapper.deleteByScheduleIdPhysically(scheduleId);
        if (memberIds == null || memberIds.isEmpty()) {
            return;
        }
        List<Long> validIds = userMapper.selectBatchIds(memberIds.stream().distinct().toList())
                .stream()
                .map(SysUser::getId)
                .toList();
        for (Long userId : validIds) {
            ScheduleMember member = new ScheduleMember();
            member.setScheduleId(scheduleId);
            member.setUserId(userId);
            member.setAttendanceStatus(0);
            memberMapper.insert(member);
        }
    }

    private void validateRange(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "开始与结束时间不能为空");
        }
        if (!end.isAfter(start)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    private ScheduleInfo requireSchedule(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "日程 ID 不能为空");
        }
        ScheduleInfo schedule = scheduleMapper.selectById(id);
        if (schedule == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "日程不存在");
        }
        return schedule;
    }

    private void checkVisible(ScheduleInfo schedule) {
        LoginUser user = SecurityUtils.requireLogin();
        if (isSuperAdmin(user) || Objects.equals(schedule.getCreatorId(), user.getId())) {
            return;
        }
        Long count = memberMapper.selectCount(new LambdaQueryWrapper<ScheduleMember>()
                .eq(ScheduleMember::getScheduleId, schedule.getId())
                .eq(ScheduleMember::getUserId, user.getId()));
        if (count == null || count == 0) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该日程");
        }
    }

    private void checkOwner(ScheduleInfo schedule) {
        LoginUser user = SecurityUtils.requireLogin();
        if (isSuperAdmin(user) || Objects.equals(schedule.getCreatorId(), user.getId())) {
            return;
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "仅日程创建人可修改或删除");
    }

    private Set<Long> memberScheduleIds(Long userId) {
        Set<Long> ids = new HashSet<>();
        memberMapper.selectList(new LambdaQueryWrapper<ScheduleMember>()
                        .eq(ScheduleMember::getUserId, userId))
                .forEach(m -> ids.add(m.getScheduleId()));
        return ids;
    }

    private boolean isSuperAdmin(LoginUser user) {
        return user.getRoles() != null && user.getRoles().contains("SUPER_ADMIN");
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

    private List<ScheduleVO> toVOList(List<ScheduleInfo> schedules, Long currentUserId) {
        List<ScheduleVO> list = new ArrayList<>();
        if (schedules.isEmpty()) {
            return list;
        }

        Map<Long, String> userNames = loadUserNames(schedules.stream().map(ScheduleInfo::getCreatorId).toList());

        Map<Long, Integer> memberCounts = new HashMap<>();
        Map<Long, Integer> myStatus = new HashMap<>();
        List<Long> ids = schedules.stream().map(ScheduleInfo::getId).toList();
        List<ScheduleMember> members = memberMapper.selectList(new LambdaQueryWrapper<ScheduleMember>()
                .in(ScheduleMember::getScheduleId, ids));
        for (ScheduleMember member : members) {
            memberCounts.merge(member.getScheduleId(), 1, Integer::sum);
            if (currentUserId != null && currentUserId.equals(member.getUserId())) {
                myStatus.put(member.getScheduleId(), member.getAttendanceStatus());
            }
        }

        for (ScheduleInfo schedule : schedules) {
            ScheduleVO vo = new ScheduleVO();
            vo.setId(schedule.getId());
            vo.setTitle(schedule.getTitle());
            vo.setContent(schedule.getContent());
            vo.setCreatorId(schedule.getCreatorId());
            vo.setCreatorName(userNames.get(schedule.getCreatorId()));
            vo.setStartTime(schedule.getStartTime());
            vo.setEndTime(schedule.getEndTime());
            vo.setLocation(schedule.getLocation());
            vo.setScheduleType(schedule.getScheduleType());
            vo.setStatus(schedule.getStatus());
            vo.setMemberCount(memberCounts.getOrDefault(schedule.getId(), 0));
            vo.setMyAttendanceStatus(myStatus.get(schedule.getId()));
            list.add(vo);
        }
        return list;
    }
}
