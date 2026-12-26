package pl.nclean.crm.ui;

import jakarta.servlet.DispatcherType;
import java.time.Duration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ContentVersionStrategy;
import org.springframework.web.servlet.resource.ResourceUrlEncodingFilter;
import org.springframework.web.servlet.resource.VersionResourceResolver;

/**
 * Lets the browser keep public styles, scripts, fonts and artwork. Template links carry a content hash, so an update
 * changes the address. The home page of the website asks for the calendar by its plain name, so that is checked for
 * a new version every time. Pages, photos and exports stay no-store through Spring Security.
 */
@Configuration
public class AssetCaching implements WebMvcConfigurer {
    private static final ContentVersionStrategy CONTENT = new ContentVersionStrategy();
    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        for (String folder : new String[]{"css", "js"}) {
            handler(registry, folder, "/{hashed:.+-[0-9a-f]{32}[.][a-z]+}", CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
            handler(registry, folder, "/**", CacheControl.noCache().cachePublic());
        }
        // Scripts also build plain addresses of artwork, so these are refreshed daily.
        for (String folder : new String[]{"font", "pixel", "pwa"}) handler(registry, folder, "/**", CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
    /** The ETag follows the content: after a return to an older release its older file is served again. */
    private static void handler(ResourceHandlerRegistry registry, String folder, String names, CacheControl cache) {
        registry.addResourceHandler("/" + folder + names).addResourceLocations("classpath:/static/" + folder + "/").setCacheControl(cache)
                .setEtagGenerator(file -> "W/\"" + CONTENT.getResourceVersion(file) + "\"")
                .resourceChain(true).addResolver(new VersionResourceResolver().addContentVersionStrategy("/**"));
    }
    /** Error screens are a separate pass through the server and need the same addresses. */
    @Bean FilterRegistrationBean<ResourceUrlEncodingFilter> resourceUrlEncodingFilter() {
        var filter = new FilterRegistrationBean<>(new ResourceUrlEncodingFilter());
        filter.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        return filter;
    }
}
