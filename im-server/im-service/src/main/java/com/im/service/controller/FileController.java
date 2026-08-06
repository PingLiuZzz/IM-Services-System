package com.im.service.controller;

import com.im.common.dto.ApiResult;
import com.im.service.service.IFileService;
import com.im.service.vo.FileUploadVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Slf4j
@RestController
@RequestMapping("/api/file")
@RequiredArgsConstructor
public class FileController {

    private final IFileService fileService;

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    @PostMapping("/upload")
    public ApiResult<FileUploadVO> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "type", defaultValue = "file") String type) throws IOException {

        byte[] content = file.getBytes();
        String originalFilename = file.getOriginalFilename();

        if ("image".equals(type)) {
            fileService.validateImageSize(content.length);
        } else {
            fileService.validateFileSize(content.length);
        }

        String relativePath = fileService.storeFile(content, originalFilename, file.getContentType());
        String url = "/api/file" + relativePath;

        FileUploadVO result = FileUploadVO.builder()
                .url(url)
                .fileName(originalFilename != null ? originalFilename : "unknown")
                .fileSize(content.length)
                .build();
        return ApiResult.success(result);
    }

    /**
     * 文件下载/内联显示，支持 Range 请求（视频进度拖动）和正确 MIME type。
     */
    @GetMapping("/{date}/{filename}")
    public void getFile(
            HttpServletRequest request,
            HttpServletResponse response,
            @PathVariable String date,
            @PathVariable String filename) throws IOException {

        // 校验 date 格式，兼容 yyyyMMdd 和 yyyy-MM-dd
        if (!date.matches("\\d{8}") && !date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            log.warn("非法的日期格式: {}", date);
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid date format");
            return;
        }

        // 校验 filename，防止路径穿越
        String safeFilename = validateFilename(filename);
        if (safeFilename == null) {
            log.warn("非法的文件名: {}", filename);
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid filename");
            return;
        }

        // 解析文件路径并验证是否在允许的目录内
        Path filePath = fileService.resolveFilePath("/" + date + "/" + safeFilename);
        Path allowedDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path normalizedPath = filePath.toAbsolutePath().normalize();

        if (!normalizedPath.startsWith(allowedDir)) {
            log.error("路径穿越攻击检测: date={}, filename={}, resolved={}", date, filename, normalizedPath);
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Access denied");
            return;
        }

        if (!Files.exists(normalizedPath) || !Files.isRegularFile(normalizedPath)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        long fileLength = Files.size(normalizedPath);
        String contentType = resolveContentType(safeFilename);
        response.setContentType(contentType);

        String rangeHeader = request.getHeader("Range");
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            String[] parts = rangeHeader.substring(6).split("-");
            long start = Long.parseLong(parts[0]);
            long end = parts.length > 1 && !parts[1].isEmpty()
                    ? Math.min(Long.parseLong(parts[1]), fileLength - 1)
                    : fileLength - 1;
            long contentLength = end - start + 1;

            response.setStatus(HttpServletResponse.SC_PARTIAL_CONTENT);
            response.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + fileLength);
            response.setHeader("Accept-Ranges", "bytes");
            response.setContentLengthLong(contentLength);

            try (InputStream in = Files.newInputStream(normalizedPath);
                 OutputStream out = response.getOutputStream()) {
                // 使用循环跳过，确保跳过指定字节数
                long skipped = 0;
                while (skipped < start) {
                    long n = in.skip(start - skipped);
                    if (n <= 0) break;
                    skipped += n;
                }

                byte[] buffer = new byte[8192];
                long remaining = contentLength;
                while (remaining > 0) {
                    int read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (read == -1) break;
                    out.write(buffer, 0, read);
                    remaining -= read;
                }
            }
        } else {
            response.setHeader("Accept-Ranges", "bytes");
            response.setHeader("Content-Length", String.valueOf(fileLength));
            Files.copy(normalizedPath, response.getOutputStream());
        }
    }

    /**
     * 校验文件名，防止路径穿越攻击。
     *
     * @param filename 原始文件名
     * @return 安全的文件名，校验失败返回 null
     */
    private String validateFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }

        // 使用 Paths.get() 提取文件名部分，自动去除路径分隔符
        String safeFilename = Paths.get(filename).getFileName().toString();

        // 二次校验，防止特殊字符
        if (safeFilename.contains("..") || safeFilename.contains("/") || safeFilename.contains("\\")) {
            return null;
        }

        // 校验文件名长度
        if (safeFilename.length() > 255) {
            return null;
        }

        return safeFilename;
    }

    private String resolveContentType(String filename) {
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0) return "application/octet-stream";
        String ext = filename.substring(dotIdx + 1).toLowerCase();
        return switch (ext) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "svg" -> "image/svg+xml";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mov" -> "video/quicktime";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg", "oga" -> "audio/ogg";
            case "pdf" -> "application/pdf";
            case "txt" -> "text/plain";
            default -> "application/octet-stream";
        };
    }
}
