package com.office.file.service.impl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.office.common.exception.BusinessException;
import com.office.common.result.PageResult;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;
import com.office.file.dto.FileQueryDTO;
import com.office.file.entity.FileInfo;
import com.office.file.mapper.FileInfoMapper;
import com.office.file.service.FileService;
import com.office.file.vo.FileUploadVO;
import com.office.file.vo.FileVO;
import com.office.system.entity.SysUser;
import com.office.system.mapper.SysUserMapper;

import jakarta.annotation.Resource;

/**
 * 文件服务实现（W2.4）。
 *
 * <p>存储策略：本地磁盘 {@code app.file.upload-dir}（默认 ./uploads），按年月分目录，
 * 文件名使用 UUID 防止覆盖与路径注入；下载前校验最终路径必须位于上传根目录内。</p>
 */
@Service
public class FileServiceImpl implements FileService {

    private static final Logger log = LoggerFactory.getLogger(FileServiceImpl.class);

    /** 单文件大小上限 20MB */
    private static final long MAX_SIZE = 20L * 1024 * 1024;

    /** 禁止上传的可执行/脚本类扩展名 */
    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "ps1", "jsp", "php", "jar", "dll", "msi", "vbs");

    private static final long MAX_PAGE_SIZE = 100L;

    @Value("${app.file.upload-dir:./uploads}")
    private String uploadDir;

    @Resource
    private FileInfoMapper fileMapper;

    @Resource
    private SysUserMapper userMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileUploadVO upload(MultipartFile file, Long categoryId, String remark) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "上传文件不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "文件大小不能超过 20MB");
        }

        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? Paths.get(file.getOriginalFilename()).getFileName().toString()
                : "未命名文件";
        String ext = extensionOf(originalName);
        if (BLOCKED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不允许上传该类型的文件");
        }

        String relativeDir = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
        String storedName = UUID.randomUUID().toString().replace("-", "") + (ext.isEmpty() ? "" : "." + ext);
        Path targetDir = rootPath().resolve(relativeDir).normalize();
        Path target = targetDir.resolve(storedName).normalize();
        if (!target.startsWith(rootPath())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "非法的文件路径");
        }

        try {
            Files.createDirectories(targetDir);
            file.transferTo(target.toFile());
        } catch (IOException e) {
            log.error("文件保存失败：{}", target, e);
            throw new BusinessException(ResultCode.SERVER_ERROR, "文件保存失败，请稍后重试");
        }

        FileInfo info = new FileInfo();
        info.setFileName(storedName);
        info.setOriginalName(originalName);
        info.setFilePath(relativeDir + "/" + storedName);
        info.setFileSize(file.getSize());
        info.setFileExt(ext);
        info.setCategoryId(categoryId);
        info.setUploaderId(SecurityUtils.getUserId());
        info.setRemark(remark);
        fileMapper.insert(info);

        return new FileUploadVO(info.getId(), originalName, file.getSize(), "/api/file/" + info.getId() + "/download");
    }

    @Override
    public PageResult<FileVO> page(FileQueryDTO query) {
        long pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1L : query.getPageNum();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10L : Math.min(query.getPageSize(), MAX_PAGE_SIZE);

        LambdaQueryWrapper<FileInfo> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(FileInfo::getOriginalName, query.getKeyword().trim());
        }
        if (query.getCategoryId() != null) {
            wrapper.eq(FileInfo::getCategoryId, query.getCategoryId());
        }
        wrapper.orderByDesc(FileInfo::getId);

        Page<FileInfo> page = fileMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.of(page.getTotal(), pageNum, pageSize, toVOList(page.getRecords()));
    }

    @Override
    public FileVO detail(Long id) {
        return toVOList(List.of(requireFile(id))).get(0);
    }

    @Override
    public Path resolveDownloadPath(Long id) {
        FileInfo info = requireFile(id);
        Path target = rootPath().resolve(info.getFilePath()).normalize();
        if (!target.startsWith(rootPath()) || !Files.exists(target)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "文件不存在或已被清理");
        }
        return target;
    }

    @Override
    public String originalNameOf(Long id) {
        FileInfo info = requireFile(id);
        return StringUtils.hasText(info.getOriginalName()) ? info.getOriginalName() : info.getFileName();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        FileInfo info = requireFile(id);
        LoginUser user = SecurityUtils.requireLogin();
        boolean superAdmin = user.getRoles() != null && user.getRoles().contains("SUPER_ADMIN");
        if (!superAdmin && !Objects.equals(info.getUploaderId(), user.getId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "仅上传人可删除该文件");
        }
        fileMapper.deleteById(id);

        Path target = rootPath().resolve(info.getFilePath()).normalize();
        try {
            if (target.startsWith(rootPath())) {
                Files.deleteIfExists(target);
            }
        } catch (IOException e) {
            log.warn("文件物理删除失败，已保留记录删除：{}", target, e);
        }
    }

    @Override
    public List<FileVO> searchFile(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "搜索关键词不能为空");
        }
        List<FileInfo> files = fileMapper.selectList(new LambdaQueryWrapper<FileInfo>()
                .like(FileInfo::getOriginalName, keyword.trim())
                .orderByDesc(FileInfo::getId)
                .last("LIMIT 20"));
        return toVOList(files);
    }

    private Path rootPath() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private FileInfo requireFile(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "文件 ID 不能为空");
        }
        FileInfo info = fileMapper.selectById(id);
        if (info == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "文件不存在");
        }
        return info;
    }

    private String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase();
    }

    private List<FileVO> toVOList(List<FileInfo> files) {
        List<FileVO> list = new ArrayList<>();
        if (files.isEmpty()) {
            return list;
        }
        Map<Long, String> names = new HashMap<>();
        List<Long> uploaderIds = files.stream()
                .map(FileInfo::getUploaderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (!uploaderIds.isEmpty()) {
            for (SysUser user : userMapper.selectBatchIds(uploaderIds)) {
                names.put(user.getId(), user.getRealName() != null ? user.getRealName() : user.getUsername());
            }
        }
        for (FileInfo info : files) {
            FileVO vo = new FileVO();
            vo.setId(info.getId());
            vo.setFileName(info.getFileName());
            vo.setOriginalName(info.getOriginalName());
            vo.setFileSize(info.getFileSize());
            vo.setFileExt(info.getFileExt());
            vo.setCategoryId(info.getCategoryId());
            vo.setUploaderId(info.getUploaderId());
            vo.setUploaderName(names.get(info.getUploaderId()));
            vo.setRemark(info.getRemark());
            vo.setCreateTime(info.getCreateTime());
            vo.setFileUrl("/api/file/" + info.getId() + "/download");
            list.add(vo);
        }
        return list;
    }
}
