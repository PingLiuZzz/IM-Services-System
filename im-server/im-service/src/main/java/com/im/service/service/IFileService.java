package com.im.service.service;

import java.nio.file.Path;

public interface IFileService {

    String storeFile(byte[] content, String originalFilename, String contentType);

    Path resolveFilePath(String relativePath);

    void validateImageSize(long size);

    void validateFileSize(long size);
}
