package com.office.file.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.office.common.result.PageResult;
import com.office.common.result.Result;
import com.office.file.dto.FileQueryDTO;
import com.office.file.service.FileService;
import com.office.file.vo.FileUploadVO;
import com.office.file.vo.FileVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;

/**
 * 文件管理接口（W2.4）。
 */
@Tag(name = "文件管理")
@RestController
@RequestMapping("/api/file")
public class FileController {

    @Resource
    private FileService fileService;

    @Operation(summary = "上传文件", description = "multipart 接收，单文件 ≤ 20MB；需 file:upload")
    @PostMapping("/upload")
    @PreAuthorize("hasPermission('file:upload')")
    public Result<FileUploadVO> upload(@RequestParam("file") MultipartFile file,
                                       @RequestParam(required = false) Long categoryId,
                                       @RequestParam(required = false) String remark) {
        return Result.success("上传成功", fileService.upload(file, categoryId, remark));
    }

    @Operation(summary = "文件分页列表", description = "支持文件名关键词与分类筛选；需 file:list")
    @GetMapping("/page")
    @PreAuthorize("hasPermission('file:list')")
    public Result<PageResult<FileVO>> page(FileQueryDTO query) {
        return Result.success(fileService.page(query));
    }

    @Operation(summary = "文件搜索", description = "关键词搜索，最多返回 20 条结构化结果（供 AI 调用）；需 file:list")
    @GetMapping("/search")
    @PreAuthorize("hasPermission('file:list')")
    public Result<List<FileVO>> search(@RequestParam String keyword) {
        return Result.success(fileService.searchFile(keyword));
    }

    @Operation(summary = "文件详情", description = "需 file:list")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission('file:list')")
    public Result<FileVO> detail(@PathVariable Long id) {
        return Result.success(fileService.detail(id));
    }

    @Operation(summary = "下载文件", description = "流式响应；需 file:download")
    @GetMapping("/{id}/download")
    @PreAuthorize("hasPermission('file:download')")
    public ResponseEntity<org.springframework.core.io.Resource> download(@PathVariable Long id) {
        Path path = fileService.resolveDownloadPath(id);
        String fileName = fileService.originalNameOf(id);
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(path));
    }

    @Operation(summary = "删除文件", description = "仅上传人或超管；需 file:delete")
    @DeleteMapping("/delete")
    @PreAuthorize("hasPermission('file:delete')")
    public Result<Void> delete(@RequestParam Long id) {
        fileService.delete(id);
        return Result.success("删除成功", null);
    }
}
