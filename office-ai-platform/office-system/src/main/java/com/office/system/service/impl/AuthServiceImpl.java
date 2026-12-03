package com.office.system.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.utils.JwtUtils;
import com.office.system.dto.LoginDTO;
import com.office.system.dto.RegisterDTO;
import com.office.system.entity.SysRole;
import com.office.system.entity.SysUser;
import com.office.system.entity.SysUserRole;
import com.office.system.mapper.SysRoleMapper;
import com.office.system.mapper.SysUserMapper;
import com.office.system.mapper.SysUserRoleMapper;
import com.office.system.service.AuthService;
import com.office.system.vo.LoginVO;

import jakarta.annotation.Resource;

/**
 * 认证服务实现（W1.3.2）。
 *
 * <p>用户不存在与密码不匹配统一返回 1001，避免暴露账号是否存在；
 * 密码校验使用 BCrypt，比对失败不区分原因。</p>
 */
@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    /** 注册默认角色编码 */
    private static final String DEFAULT_ROLE_CODE = "EMPLOYEE";

    @Resource
    private SysUserMapper userMapper;

    @Resource
    private SysRoleMapper roleMapper;

    @Resource
    private SysUserRoleMapper userRoleMapper;

    @Resource
    private PasswordEncoder passwordEncoder;

    @Resource
    private JwtUtils jwtUtils;

    @Override
    public LoginVO login(LoginDTO dto) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername()));

        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }

        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被禁用，请联系管理员");
        }

        String token = jwtUtils.createToken(user.getId(), user.getUsername());
        log.info("用户登录成功：id={}，username={}", user.getId(), user.getUsername());
        return new LoginVO(token, jwtUtils.getExpireSeconds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LoginVO register(RegisterDTO dto) {
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername()));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.USER_EXISTS);
        }

        SysRole defaultRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, DEFAULT_ROLE_CODE));
        if (defaultRole == null) {
            throw new BusinessException(ResultCode.SERVER_ERROR, "默认角色未初始化，请先执行数据库脚本");
        }

        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(dto.getRealName() == null || dto.getRealName().isBlank()
                ? dto.getUsername() : dto.getRealName().trim());
        user.setStatus(1);
        userMapper.insert(user);

        SysUserRole userRole = new SysUserRole();
        userRole.setUserId(user.getId());
        userRole.setRoleId(defaultRole.getId());
        userRoleMapper.insert(userRole);

        String token = jwtUtils.createToken(user.getId(), user.getUsername());
        log.info("用户注册成功：id={}，username={}，role={}", user.getId(), user.getUsername(), DEFAULT_ROLE_CODE);
        return new LoginVO(token, jwtUtils.getExpireSeconds());
    }
}
