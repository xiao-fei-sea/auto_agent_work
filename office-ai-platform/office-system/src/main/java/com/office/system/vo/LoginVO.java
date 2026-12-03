package com.office.system.vo;

import lombok.Data;

/**
 * 登录响应：JWT Token 与有效期。
 */
@Data
public class LoginVO {

    private String token;

    /** 有效期（秒） */
    private Long expiresIn;

    public LoginVO(String token, Long expiresIn) {
        this.token = token;
        this.expiresIn = expiresIn;
    }
}
