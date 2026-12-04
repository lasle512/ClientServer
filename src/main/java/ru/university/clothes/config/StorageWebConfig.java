package ru.university.clothes.config;

import java.nio.file.Path;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class StorageWebConfig implements WebMvcConfigurer {
    private final StorageProperties storage;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String directory = StorageProperties.PRODUCT_PHOTOS_DIRECTORY;
        String location = Path.of(storage.getRootDir(), directory).toAbsolutePath().normalize().toUri().toString();
        registry.addResourceHandler("/" + directory + "/**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/");
    }
}
