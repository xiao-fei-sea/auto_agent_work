package com.office.file.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 文件上传响应（POST /api/file/upload）。
 */
@Data
@AllArgsConstructor
public class FileUploadVO {

    private Long fileId;

    private String fileName;

    private Long fileSize;

    private String fileUrl;
}
