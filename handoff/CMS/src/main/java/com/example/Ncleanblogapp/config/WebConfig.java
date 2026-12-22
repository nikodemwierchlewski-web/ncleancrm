package com.example.Ncleanblogapp.config;

import java.util.concurrent.TimeUnit;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;
import org.springframework.web.servlet.resource.VersionResourceResolver;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private static final CacheControl MONTH = CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic();

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Mapujemy URL /uploads/** na fizyczną ścieżkę w systemie plików
        registry.addResourceHandler("/uploads/**").addResourceLocations("file:uploads/").setCacheControl(MONTH);
        // Adres pliku zawiera skrót treści, więc po wdrożeniu nikt nie zobaczy starego wyglądu z pamięci przeglądarki.
        for (String folder : new String[] {"css", "js", "font", "image", "favicon"}) {
            registry.addResourceHandler("/" + folder + "/**")
                .addResourceLocations("classpath:/static/" + folder + "/")
                .setCacheControl(MONTH)
                .resourceChain(true)
                .addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
        }
    }

    @Bean
    public ResourceUrlEncodingFilter resourceUrlEncodingFilter() {
        return new ResourceUrlEncodingFilter();
    }
}
