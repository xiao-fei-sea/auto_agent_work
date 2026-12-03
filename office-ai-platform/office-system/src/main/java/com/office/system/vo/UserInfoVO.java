package com.office.system.vo;

import java.util.List;

import lombok.Data;

/**
 * 当前用户信息响应（GET /api/user/info）。
 */
@Data
public class UserInfoVO {

    private Long userId;

    private String username;

    private String realName;

    private Long deptId;

    private String deptName;

    private List<String> roles;

    private List<String> permissions;
}
