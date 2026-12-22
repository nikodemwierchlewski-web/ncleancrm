package com.example.Ncleanblogapp.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry){
        // Mapujemy URL /uploads/** na fizyczną ścieżkę w systemie plików */
        registry.addResourceHandler("/uploads/**").addResourceLocations("file:uploads/");
    }
}
