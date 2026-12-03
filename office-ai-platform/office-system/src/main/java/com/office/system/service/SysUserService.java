package com.office.system.service;

import com.office.common.security.LoginUser;
import com.office.system.vo.UserInfoVO;

/**
 * 系统用户服务（W1.3.3 / W1.3.4）。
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
}
