package com.office.common.security;

import java.io.Serializable;
import java.util.List;
import java.util.Set;

import lombok.Data;

/**
 * 登录用户可信上下文对象。
 *
 * <p>由 W1.3 的 JWT 认证过滤器解析 Token 后填充，
 * 通过 {@code SecurityContextHolder} 传递；<b>禁止</b>从大模型输出
 * 或请求参数中构造本对象，见《07-编码规范》第 2.7 节。</p>
 */
@Data
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户 ID */
    private Long id;

    /** 登录名 */
    private String username;

    /** 姓名 */
    private String realName;

    /** 所属部门 ID */
    private Long deptId;

    /** 角色编码集合，如 SUPER_ADMIN */
    private List<String> roles;

    /** 权限点集合，如 task:create */
    private Set<String> permissions;
}
