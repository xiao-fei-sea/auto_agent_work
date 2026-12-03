package com.office.file.service;

import org.springframework.web.multipart.MultipartFile;

import com.office.common.result.PageResult;
import com.office.file.dto.FileQueryDTO;
import com.office.file.vo.FileUploadVO;
import com.office.file.vo.FileVO;

import java.nio.file.Path;

/**
 * 文件服务（W2.4）。
 */
public interface FileService {

    /**
     * 上传文件：校验大小与扩展名黑名单，落盘后写入 file_info。
     */
    FileUploadVO upload(MultipartFile file, Long categoryId, String remark);

    /** 文件分页列表：支持文件名关键词与分类筛选 */
    PageResult<FileVO> page(FileQueryDTO query);

    /** 文件详情 */
    FileVO detail(Long id);

    /** 获取下载用的物理路径（含路径越界校验） */
    Path resolveDownloadPath(Long id);

    /** 下载时使用的原始文件名 */
    String originalNameOf(Long id);

    /** 删除文件（逻辑删除）：仅上传人或超管 */
    void delete(Long id);

    /**
     * 结构化文件搜索（W2.4.4，供 File Agent 调用）。
     *
     * @param keyword 关键词，按原始文件名匹配
     * @return 最多 20 条结构化结果
     */
    java.util.List<FileVO> searchFile(String keyword);
}
