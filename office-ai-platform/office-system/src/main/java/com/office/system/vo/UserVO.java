package com.office.system.vo;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 用户分页列表项响应（GET /api/user/page）。
 */
@Data
public class UserVO {

    private Long id;

    private String username;

    private String realName;

    private String phone;

    private String email;

    private Long deptId;

    private String deptName;

    /** 状态：0 禁用 1 启用 */
    private Integer status;

    private List<Long> roleIds;

    private List<String> roleNames;

    private LocalDateTime createTime;
}
