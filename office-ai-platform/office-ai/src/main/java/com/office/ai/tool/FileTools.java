package com.office.ai.tool;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.llm.LlmChatRequest;
import com.office.ai.llm.LlmChatResponse;
import com.office.ai.llm.LlmClient;
import com.office.ai.llm.LlmMessage;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.file.service.FileService;
import com.office.file.vo.FileVO;

import jakarta.annotation.Resource;

/**
 * 文件工具集（W3.3.5）。
 *
 * <p>摘要能力：提取纯文本文件内容 → 分段调用模型 → 汇总；
 * 大文件按 6000 字符分段、最多处理 3 段，避免超出上下文与超时。
 * 未配置模型时退化为本地摘要（保留原文关键片段）。</p>
 */
@Component
public class FileTools implements ToolProvider {

    private static final Logger log = LoggerFactory.getLogger(FileTools.class);

    private static final Set<String> TEXT_EXTENSIONS = Set.of(
            "txt", "md", "csv", "json", "log", "xml", "html", "sql", "java", "js", "ts",
            "vue", "py", "yml", "yaml", "properties");

    private static final int MAX_CHARS = 18000;

    private static final int CHUNK_SIZE = 6000;

    @Resource
    private FileService fileService;

    @Resource
    private LlmClient llmClient;

    @OfficeTool(name = "searchFile", group = "FILE", permission = "file:list",
            description = "按文件名关键字搜索文件，返回文件 ID、名称、大小与上传人")
    public Map<String, Object> searchFile(
            @ToolParam(value = "keyword", description = "文件名关键字") String keyword) {

        List<FileVO> files = fileService.searchFile(keyword);
        List<Map<String, Object>> items = files.stream().map(file -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", file.getId());
            item.put("fileName", file.getOriginalName());
            item.put("fileSize", file.getFileSize());
            item.put("fileExt", file.getFileExt());
            item.put("uploaderName", file.getUploaderName());
            item.put("createTime", file.getCreateTime());
            return item;
        }).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("total", items.size());
        result.put("files", items);
        result.put("message", items.isEmpty() ? "未找到匹配的文件" : "共找到 " + items.size() + " 个文件");
        return result;
    }

    @OfficeTool(name = "summarizeFile", group = "FILE", permission = "file:list",
            description = "对指定文件生成中文摘要：可传 fileId，或传文件名关键字自动匹配第一个文件；支持 txt/md/csv/json 等文本文件")
    public Map<String, Object> summarizeFile(
            @ToolParam(value = "fileId", description = "文件 ID，可空") Long fileId,
            @ToolParam(value = "keyword", description = "文件名关键字，fileId 为空时使用") String keyword) {

        FileVO file = locateFile(fileId, keyword);
        String text = readText(file);
        String summary;
        if (!StringUtils.hasText(text)) {
            summary = "文件「" + file.getOriginalName() + "」不是可解析的文本格式（或内容为空），"
                    + "仅能提供基础信息：大小 " + readableSize(file.getFileSize())
                    + "，上传人 " + file.getUploaderName() + "。";
        } else {
            summary = summarize(file.getOriginalName(), text);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("fileId", file.getId());
        result.put("fileName", file.getOriginalName());
        result.put("charCount", text == null ? 0 : text.length());
        result.put("summary", summary);
        result.put("message", "已生成《" + file.getOriginalName() + "》摘要");
        return result;
    }

    private FileVO locateFile(Long fileId, String keyword) {
        if (fileId != null) {
            return fileService.detail(fileId);
        }
        if (!StringUtils.hasText(keyword)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请提供文件 ID 或文件名关键字");
        }
        List<FileVO> files = fileService.searchFile(keyword);
        if (files.isEmpty()) {
            throw new BusinessException(ResultCode.NOT_FOUND, "未找到文件：" + keyword);
        }
        return files.get(0);
    }

    /** 读取文本文件内容，非文本扩展名返回 null */
    private String readText(FileVO file) {
        String ext = file.getFileExt() == null ? "" : file.getFileExt().toLowerCase();
        if (!TEXT_EXTENSIONS.contains(ext)) {
            return null;
        }
        Path path = fileService.resolveDownloadPath(file.getId());
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) != -1 && builder.length() < MAX_CHARS) {
                builder.append(buffer, 0, Math.min(read, MAX_CHARS - builder.length()));
            }
        } catch (Exception e) {
            log.warn("读取文件失败：{}，{}", file.getOriginalName(), e.getMessage());
            return null;
        }
        return builder.toString();
    }

    private String summarize(String fileName, String text) {
        if (!llmClient.isAvailable()) {
            return localSummary(fileName, text);
        }
        List<String> chunks = splitChunks(text);
        List<String> summaries = new ArrayList<>();
        for (String chunk : chunks) {
            LlmChatRequest request = new LlmChatRequest();
            request.getMessages().add(LlmMessage.system(
                    "你是办公文档摘要助手，只用中文输出 5 条以内的要点，不要编造原文没有的信息。"));
            request.getMessages().add(LlmMessage.user(
                    "文件：" + fileName + "\n内容：\n" + chunk));
            request.setTemperature(0.2);
            try {
                LlmChatResponse response = llmClient.chat(request);
                if (StringUtils.hasText(response.getContent())) {
                    summaries.add(response.getContent().trim());
                }
            } catch (Exception e) {
                log.warn("模型摘要失败，使用本地摘要：{}", e.getMessage());
                return localSummary(fileName, text);
            }
        }
        if (summaries.isEmpty()) {
            return localSummary(fileName, text);
        }
        return String.join("\n", summaries);
    }

    private List<String> splitChunks(String text) {
        List<String> chunks = new ArrayList<>();
        for (int start = 0; start < text.length() && chunks.size() < 3; start += CHUNK_SIZE) {
            chunks.add(text.substring(start, Math.min(text.length(), start + CHUNK_SIZE)));
        }
        return chunks;
    }

    private String localSummary(String fileName, String text) {
        String compact = text.replaceAll("\\s+", " ").trim();
        String snippet = compact.length() <= 500 ? compact : compact.substring(0, 500) + "...";
        return "【本地摘要】" + fileName + " 共 " + text.length() + " 字符。核心内容：" + snippet;
    }

    private String readableSize(Long size) {
        if (size == null) {
            return "-";
        }
        if (size < 1024) {
            return size + " B";
        }
        if (size < 1024 * 1024) {
            return String.format("%.1f KB", size / 1024.0);
        }
        return String.format("%.1f MB", size / (1024.0 * 1024));
    }
}
