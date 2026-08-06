package com.im.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "file")
public class FileUploadConfig {

    private String uploadDir = "./uploads";
    private long imageMaxSize = 5 * 1024 * 1024;
    private long fileMaxSize = 20 * 1024 * 1024;
}
