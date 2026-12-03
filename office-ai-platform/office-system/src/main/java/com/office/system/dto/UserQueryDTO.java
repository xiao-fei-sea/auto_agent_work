package com.office.system.dto;

import lombok.Data;

/**
 * 用户分页查询参数（GET /api/user/page）。
 */
@Data
public class UserQueryDTO {

    private Long pageNum = 1L;

    private Long pageSize = 10L;

    /** 用户名模糊查询 */
    private String username;

    /** 姓名模糊查询 */
    private String realName;

    private Long deptId;

    /** 状态：0 禁用 1 启用 */
    private Integer status;
}
