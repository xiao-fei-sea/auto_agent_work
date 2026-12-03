package com.office.system.dto;

import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * 用户新增/修改请求参数（POST /api/user/create、PUT /api/user/update）。
 *
 * <p>修改时 password 留空表示不修改密码。</p>
 */
@Data
public class UserDTO {

    /** 修改时必填 */
    private Long id;

    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9_]{4,20}$", message = "用户名需为 4-20 位字母、数字或下划线")
    private String username;

    /** 新增必填；修改留空则不修改 */
    @Size(min = 6, max = 32, message = "密码长度需为 6-32 位")
    private String password;

    @Size(max = 50, message = "姓名最长 50 字")
    private String realName;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    @Email(message = "邮箱格式不正确")
    private String email;

    private Long deptId;

    /** 状态：0 禁用 1 启用，新增缺省为 1 */
    private Integer status;

    /** 角色 ID 集合，null 表示不调整 */
    private List<Long> roleIds;
}
