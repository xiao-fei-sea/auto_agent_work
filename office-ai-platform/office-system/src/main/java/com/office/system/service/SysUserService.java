package com.office.system.service;

import com.office.common.result.PageResult;
import com.office.common.security.LoginUser;
import com.office.system.dto.UserDTO;
import com.office.system.dto.UserQueryDTO;
import com.office.system.vo.UserInfoVO;
import com.office.system.vo.UserVO;

/**
 * 用户管理服务（W2.1.3）。
 */
public interface SysUserService {

    /**
     * 按用户 ID 组装可信上下文（JWT 过滤器调用）。
     *
     * @return 用户不存在或已禁用时返回 null
     */
    LoginUser loadLoginUser(Long userId);

    /**
     * 查询当前登录用户的完整信息（GET /api/user/info）。
     */
    UserInfoVO getUserInfo();

    /**
     * 用户分页查询：支持用户名/姓名模糊、部门、状态筛选。
     */
    PageResult<UserVO> page(UserQueryDTO query);

    /**
     * 新增用户：密码 BCrypt 加密，绑定角色。
     */
    void create(UserDTO dto);

    /**
     * 修改用户：密码留空不改；roleIds 非空则重建角色绑定。
     */
    void update(UserDTO dto);

    /**
     * 删除用户（逻辑删除）：禁止删除当前登录账号与超级管理员。
     */
    void delete(Long id);
}
