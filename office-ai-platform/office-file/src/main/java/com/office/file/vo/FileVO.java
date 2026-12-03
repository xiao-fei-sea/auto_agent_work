package com.office.file.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 文件列表/详情响应（W2.4.2）。
 */
@Data
public class FileVO {

    private Long id;

    private String fileName;

    private String originalName;

    private Long fileSize;

    private String fileExt;

    private Long categoryId;

    private Long uploaderId;

    private String uploaderName;

    private String remark;

    private LocalDateTime createTime;

    /** 下载地址，供前端与 AI 引用 */
    private String fileUrl;
}
