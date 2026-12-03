package com.office.system.service.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.office.common.annotation.OperationLog;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.system.dto.DeptDTO;
import com.office.system.entity.SysDept;
import com.office.system.entity.SysUser;
import com.office.system.mapper.SysDeptMapper;
import com.office.system.mapper.SysUserMapper;
import com.office.system.service.SysDeptService;
import com.office.system.vo.DeptTreeVO;

import jakarta.annotation.Resource;

/**
 * 部门服务实现（W2.1.1 / W2.1.2）。
 *
 * <p>树形结构在内存中一次构建，避免逐层查询；名称/状态过滤时保留命中节点的祖先链，
 * 保证前端树不会出现孤立子节点。</p>
 */
@Service
public class SysDeptServiceImpl implements SysDeptService {

    /** 上级链最大回溯层数，防御脏数据造成的死循环 */
    private static final int MAX_DEPTH = 32;

    @Resource
    private SysDeptMapper deptMapper;

    @Resource
    private SysUserMapper userMapper;

    @Override
    public List<DeptTreeVO> tree(String deptName, Integer status) {
        List<SysDept> depts = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                .orderByAsc(SysDept::getParentId)
                .orderByAsc(SysDept::getId));

        Map<Long, String> leaderNames = loadLeaderNames(depts);

        Map<Long, DeptTreeVO> nodeMap = new LinkedHashMap<>();
        for (SysDept dept : depts) {
            nodeMap.put(dept.getId(), toVO(dept, leaderNames.get(dept.getLeaderId())));
        }

        List<DeptTreeVO> roots = new ArrayList<>();
        for (SysDept dept : depts) {
            DeptTreeVO node = nodeMap.get(dept.getId());
            DeptTreeVO parent = dept.getParentId() == null ? null : nodeMap.get(dept.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }

        if ((deptName == null || deptName.isBlank()) && status == null) {
            return roots;
        }

        List<DeptTreeVO> filtered = new ArrayList<>();
        for (DeptTreeVO root : roots) {
            DeptTreeVO kept = prune(root, deptName, status);
            if (kept != null) {
                filtered.add(kept);
            }
        }
        return filtered;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "部门管理", operation = "新增部门")
    public void create(DeptDTO dto) {
        Long parentId = normalizeParentId(dto.getParentId());
        checkParent(parentId, null);
        checkDuplicateName(null, dto.getDeptName(), parentId);

        SysDept dept = new SysDept();
        dept.setDeptName(dto.getDeptName().trim());
        dept.setParentId(parentId);
        dept.setLeaderId(dto.getLeaderId());
        dept.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        deptMapper.insert(dept);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "部门管理", operation = "修改部门")
    public void update(DeptDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部门 ID 不能为空");
        }
        SysDept existing = deptMapper.selectById(dto.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "部门不存在");
        }

        Long parentId = normalizeParentId(dto.getParentId());
        checkParent(parentId, dto.getId());
        checkDuplicateName(dto.getId(), dto.getDeptName(), parentId);

        existing.setDeptName(dto.getDeptName().trim());
        existing.setParentId(parentId);
        existing.setLeaderId(dto.getLeaderId());
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        deptMapper.updateById(existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "部门管理", operation = "删除部门")
    public void delete(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部门 ID 不能为空");
        }
        SysDept dept = deptMapper.selectById(id);
        if (dept == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "部门不存在");
        }

        Long children = deptMapper.selectCount(new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getParentId, id));
        if (children != null && children > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该部门下存在下级部门，无法删除");
        }

        Long users = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getDeptId, id));
        if (users != null && users > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该部门下存在用户，无法删除");
        }

        deptMapper.deleteById(id);
    }

    /** 批量查询负责人姓名（缺省使用用户名） */
    private Map<Long, String> loadLeaderNames(List<SysDept> depts) {
        List<Long> leaderIds = depts.stream()
                .map(SysDept::getLeaderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> names = new HashMap<>();
        if (leaderIds.isEmpty()) {
            return names;
        }
        for (SysUser user : userMapper.selectBatchIds(leaderIds)) {
            names.put(user.getId(), user.getRealName() != null ? user.getRealName() : user.getUsername());
        }
        return names;
    }

    private DeptTreeVO toVO(SysDept dept, String leaderName) {
        DeptTreeVO vo = new DeptTreeVO();
        vo.setId(dept.getId());
        vo.setDeptName(dept.getDeptName());
        vo.setParentId(dept.getParentId());
        vo.setLeaderId(dept.getLeaderId());
        vo.setLeaderName(leaderName);
        vo.setStatus(dept.getStatus());
        return vo;
    }

    /** 过滤：命中节点保留，未命中但有命中后代的节点也保留（沿祖先链上溯） */
    private DeptTreeVO prune(DeptTreeVO node, String deptName, Integer status) {
        List<DeptTreeVO> keptChildren = new ArrayList<>();
        for (DeptTreeVO child : node.getChildren()) {
            DeptTreeVO kept = prune(child, deptName, status);
            if (kept != null) {
                keptChildren.add(kept);
            }
        }

        boolean nameMatch = deptName == null || deptName.isBlank()
                || node.getDeptName().contains(deptName.trim());
        boolean statusMatch = status == null || status.equals(node.getStatus());

        if (!nameMatch || !statusMatch) {
            if (keptChildren.isEmpty()) {
                return null;
            }
            DeptTreeVO copy = toCopy(node);
            copy.setChildren(keptChildren);
            return copy;
        }

        DeptTreeVO copy = toCopy(node);
        copy.setChildren(keptChildren);
        return copy;
    }

    private DeptTreeVO toCopy(DeptTreeVO source) {
        DeptTreeVO copy = new DeptTreeVO();
        copy.setId(source.getId());
        copy.setDeptName(source.getDeptName());
        copy.setParentId(source.getParentId());
        copy.setLeaderId(source.getLeaderId());
        copy.setLeaderName(source.getLeaderName());
        copy.setStatus(source.getStatus());
        return copy;
    }

    private Long normalizeParentId(Long parentId) {
        return parentId == null ? 0L : parentId;
    }

    /** 校验上级部门存在且不构成环 */
    private void checkParent(Long parentId, Long selfId) {
        Long cursor = parentId;
        int depth = 0;
        while (cursor != null && cursor != 0L) {
            if (cursor.equals(selfId)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "上级部门不能是当前部门或其下级部门");
            }
            SysDept parent = deptMapper.selectById(cursor);
            if (parent == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "上级部门不存在");
            }
            cursor = parent.getParentId();
            if (++depth > MAX_DEPTH) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "部门层级异常，请检查上级部门配置");
            }
        }
    }

    private void checkDuplicateName(Long excludeId, String deptName, Long parentId) {
        LambdaQueryWrapper<SysDept> wrapper = new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getParentId, parentId)
                .eq(SysDept::getDeptName, deptName.trim());
        if (excludeId != null) {
            wrapper.ne(SysDept::getId, excludeId);
        }
        Long count = deptMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "同级部门下已存在同名部门");
        }
    }
}
