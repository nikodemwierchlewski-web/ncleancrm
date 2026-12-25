package com.example.Ncleanblogapp.config;

import java.util.concurrent.TimeUnit;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ContentVersionStrategy;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;
import org.springframework.web.servlet.resource.VersionResourceResolver;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private static final CacheControl MONTH = CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic();
    private static final ContentVersionStrategy CONTENT = new ContentVersionStrategy();

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Mapujemy URL /uploads/** na fizyczną ścieżkę w systemie plików
        registry.addResourceHandler("/uploads/**").addResourceLocations("file:uploads/").setCacheControl(MONTH);
        // Przeglądarki i wyszukiwarki pytają o ten adres same, bez linku na stronie.
        registry.addResourceHandler("/favicon.ico").addResourceLocations("classpath:/static/favicon/").setCacheControl(MONTH);
        // Adres pliku zawiera skrót treści, więc po wdrożeniu nikt nie zobaczy starego wyglądu z pamięci przeglądarki.
        for (String folder : new String[] {"css", "js", "font", "image", "favicon"}) {
            files(registry, folder, "/{hashed:.+-[0-9a-f]{32}[.][a-z0-9]+}", MONTH);
            // Bez skrótu w nazwie przeglądarka za każdym razem pyta, czy plik się nie zmienił.
            files(registry, folder, "/**", CacheControl.noCache().cachePublic());
        }
    }

    private static void files(ResourceHandlerRegistry registry, String folder, String names, CacheControl cache) {
        registry.addResourceHandler("/" + folder + names)
            .addResourceLocations("classpath:/static/" + folder + "/")
            .setCacheControl(cache)
            .setEtagGenerator(file -> "W/\"" + CONTENT.getResourceVersion(file) + "\"")
            .resourceChain(true)
            .addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
    }

    // Ekrany błędów przechodzą przez serwer osobno, też mają dostać adresy ze skrótem.
    @Bean
    public FilterRegistrationBean<ResourceUrlEncodingFilter> resourceUrlEncodingFilter() {
        var filter = new FilterRegistrationBean<>(new ResourceUrlEncodingFilter());
        filter.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        return filter;
    }
}
