package com.office.ai.dto;

import lombok.Data;

/**
 * 会话分页查询参数（W3.2.2）。
 */
@Data
public class SessionQueryDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    /** 会话标题关键字 */
    private String keyword;
}
