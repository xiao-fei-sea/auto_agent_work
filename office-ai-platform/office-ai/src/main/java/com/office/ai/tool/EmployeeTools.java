package com.office.ai.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.office.system.entity.SysUser;

import jakarta.annotation.Resource;

/**
 * 员工查询工具（W3.3.4）。
 *
 * <p>仅返回姓名、用户名、部门等公开信息，不返回手机号与邮箱；
 * 供 Planner 解析「负责人是谁」以及对话中查人使用。</p>
 */
@Component
public class EmployeeTools implements ToolProvider {

    @Resource
    private EmployeeResolver employeeResolver;

    @OfficeTool(name = "searchEmployee", group = "EMPLOYEE",
            description = "按姓名或用户名搜索员工，返回员工 ID、姓名与部门，用于确定任务负责人或会议参与人")
    public Map<String, Object> searchEmployee(
            @ToolParam(value = "keyword", description = "员工姓名或用户名关键字") String keyword) {

        List<SysUser> users = employeeResolver.search(keyword, 10);
        List<Map<String, Object>> items = users.stream().map(user -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", user.getId());
            item.put("username", user.getUsername());
            item.put("realName", user.getRealName());
            item.put("deptId", user.getDeptId());
            item.put("deptName", employeeResolver.deptName(user.getDeptId()));
            return item;
        }).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("total", items.size());
        result.put("employees", items);
        result.put("message", items.isEmpty() ? "未找到匹配的员工" : "共找到 " + items.size() + " 名员工");
        return result;
    }
}
