package com.office.file.dto;

import lombok.Data;

/**
 * 文件分页查询参数（GET /api/file/page，W2.4.2）。
 */
@Data
public class FileQueryDTO {

    private Long pageNum = 1L;

    private Long pageSize = 10L;

    /** 文件名关键词（原始文件名模糊匹配） */
    private String keyword;

    private Long categoryId;
}
