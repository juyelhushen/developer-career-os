package com.developercareeros.api.resume.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties(prefix = "app.documents.upload")
public class ResumeUploadProperties {
    private DataSize maxSize = DataSize.ofMegabytes(10);

    public DataSize getMaxSize() {
        return maxSize;
    }

    public void setMaxSize(DataSize maxSize) {
        this.maxSize = maxSize;
    }
}


