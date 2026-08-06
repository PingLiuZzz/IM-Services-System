package com.im.service.service.impl;

import com.im.common.exception.BusinessException;
import com.im.service.config.FileUploadConfig;
import com.im.service.service.IFileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Slf4j
@Service("fileService")
@RequiredArgsConstructor
public class FileServiceImpl implements IFileService {

    private final FileUploadConfig config;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Override
    public String storeFile(byte[] content, String originalFilename, String contentType) {
        String dateDir = LocalDate.now().format(DATE_FMT);
        String ext = extractExtension(originalFilename);
        String storedName = UUID.randomUUID().toString().replace("-", "") + (ext.isEmpty() ? "" : "." + ext);

        Path dirPath = Paths.get(config.getUploadDir(), dateDir);
        try {
            Files.createDirectories(dirPath);
            Path filePath = dirPath.resolve(storedName);
            Files.write(filePath, content);
            log.info("文件已存储: {}", filePath);
            return "/" + dateDir + "/" + storedName;
        } catch (IOException e) {
            throw new BusinessException(500, "文件存储失败");
        }
    }

    @Override
    public Path resolveFilePath(String relativePath) {
        return Paths.get(config.getUploadDir(), relativePath);
    }

    @Override
    public void validateImageSize(long size) {
        if (size > config.getImageMaxSize()) {
            throw new BusinessException(400, "图片大小不能超过 5MB");
        }
    }

    @Override
    public void validateFileSize(long size) {
        if (size > config.getFileMaxSize()) {
            throw new BusinessException(400, "文件大小不能超过 20MB");
        }
    }

    private String extractExtension(String filename) {
        if (filename == null || !filename.contains(".")) return "";
        return filename.substring(filename.lastIndexOf(".") + 1).toLowerCase();
    }
}
