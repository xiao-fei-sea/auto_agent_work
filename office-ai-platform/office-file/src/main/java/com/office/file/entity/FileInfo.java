package com.office.file.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 文件实体（file_info，W2.4.1）。
 */
@Data
@TableName("file_info")
public class FileInfo {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 存储文件名（UUID + 扩展名） */
    private String fileName;

    /** 原始文件名 */
    private String originalName;

    /** 相对存储路径 */
    private String filePath;

    private Long fileSize;

    private String fileExt;

    private Long categoryId;

    private Long uploaderId;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
