package com.office.admin.vo;

import lombok.Data;

/**
 * 系统配置项响应（GET /api/admin/config/list）。
 */
@Data
public class SysConfigVO {

    private Long id;

    private String configKey;

    private String configValue;

    private String description;
}
