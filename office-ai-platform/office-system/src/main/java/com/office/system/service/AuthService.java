package com.office.system.service;

import com.office.system.dto.LoginDTO;
import com.office.system.dto.RegisterDTO;
import com.office.system.vo.LoginVO;

/**
 * 认证服务（W1.3.2，注册接口随用户需求补充）。
 */
public interface AuthService {

    /**
     * 登录：用户名 + BCrypt 密码校验，成功签发 JWT。
     *
     * @throws com.office.common.exception.BusinessException 密码错误 1001 / 账号禁用 403
     */
    LoginVO login(LoginDTO dto);

    /**
     * 注册：创建用户（默认 EMPLOYEE 角色、状态启用），成功后自动登录签发 JWT。
     *
     * @throws com.office.common.exception.BusinessException 用户名已存在 1002
     */
    LoginVO register(RegisterDTO dto);
}
