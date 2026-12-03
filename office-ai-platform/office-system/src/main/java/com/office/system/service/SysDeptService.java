package com.office.system.service;

import java.util.List;

import com.office.system.dto.DeptDTO;
import com.office.system.vo.DeptTreeVO;

/**
 * 部门服务（W2.1.1 / W2.1.2）。
 */
public interface SysDeptService {

    /**
     * 部门树查询：递归构建，支持名称模糊与状态过滤（命中节点的祖先链保留）。
     *
     * @param deptName 部门名称关键词，可空
     * @param status   状态，可空
     */
    List<DeptTreeVO> tree(String deptName, Integer status);

    /**
     * 新增部门：校验上级部门存在、同级重名。
     */
    void create(DeptDTO dto);

    /**
     * 修改部门：校验上级部门存在、不能形成环、同级重名。
     */
    void update(DeptDTO dto);

    /**
     * 删除部门（逻辑删除）：存在下级部门或部门下有用户时拒绝。
     */
    void delete(Long id);
}
