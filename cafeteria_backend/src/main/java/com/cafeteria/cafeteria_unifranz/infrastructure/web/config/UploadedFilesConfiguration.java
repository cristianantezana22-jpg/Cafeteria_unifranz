package com.cafeteria.cafeteria_unifranz.infrastructure.web.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.cafeteria.cafeteria_unifranz.application.services.ProductImageStorageService;

@Configuration
public class UploadedFilesConfiguration implements WebMvcConfigurer {

    private final ProductImageStorageService imageStorage;

    public UploadedFilesConfiguration(ProductImageStorageService imageStorage) {
        this.imageStorage = imageStorage;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String uploadLocation = imageStorage.getUploadDirectory().toUri().toString();
        if (!uploadLocation.endsWith("/")) {
            uploadLocation += "/";
        }
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploadLocation);
    }
}
