package pl.nclean.crm.ui;

import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;
import org.springframework.web.servlet.resource.VersionResourceResolver;

/**
 * Lets the browser keep public styles, scripts, fonts and artwork. Template links carry a content hash, so an update
 * changes the address. Pages, photos and exports stay no-store through Spring Security.
 */
@Configuration
public class AssetCaching implements WebMvcConfigurer {
    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        for (String folder : new String[]{"css", "js"}) handler(registry, folder, CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        // Scripts also build plain addresses of artwork, so these are refreshed daily.
        for (String folder : new String[]{"font", "pixel"}) handler(registry, folder, CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
    private static void handler(ResourceHandlerRegistry registry, String folder, CacheControl cache) {
        registry.addResourceHandler("/" + folder + "/**").addResourceLocations("classpath:/static/" + folder + "/").setCacheControl(cache)
                .resourceChain(true).addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
    }
    @Bean ResourceUrlEncodingFilter resourceUrlEncodingFilter() { return new ResourceUrlEncodingFilter(); }
}
