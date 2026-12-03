package com.office.system.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.Result;
import com.office.system.dto.DeptDTO;
import com.office.system.service.SysDeptService;
import com.office.system.vo.DeptTreeVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 部门管理接口（W2.1.1 / W2.1.2）。
 */
@Tag(name = "部门管理")
@RestController
@RequestMapping("/api/dept")
public class DeptController {

    @Resource
    private SysDeptService deptService;

    @Operation(summary = "部门树查询", description = "递归构建部门树，支持名称模糊与状态过滤；需 dept:list")
    @GetMapping("/tree")
    @PreAuthorize("hasPermission('dept:list')")
    public Result<List<DeptTreeVO>> tree(@RequestParam(required = false) String deptName,
                                         @RequestParam(required = false) Integer status) {
        return Result.success(deptService.tree(deptName, status));
    }

    @Operation(summary = "新增部门", description = "校验上级部门与同级重名；需 dept:create")
    @PostMapping("/create")
    @PreAuthorize("hasPermission('dept:create')")
    public Result<Void> create(@RequestBody @Valid DeptDTO dto) {
        deptService.create(dto);
        return Result.success("新增成功", null);
    }

    @Operation(summary = "修改部门", description = "校验上级部门不构成环与同级重名；需 dept:update")
    @PutMapping("/update")
    @PreAuthorize("hasPermission('dept:update')")
    public Result<Void> update(@RequestBody @Valid DeptDTO dto) {
        deptService.update(dto);
        return Result.success("修改成功", null);
    }

    @Operation(summary = "删除部门", description = "存在下级部门或部门下有用户时拒绝；需 dept:delete")
    @DeleteMapping("/delete")
    @PreAuthorize("hasPermission('dept:delete')")
    public Result<Void> delete(@RequestParam Long id) {
        deptService.delete(id);
        return Result.success("删除成功", null);
    }
}
