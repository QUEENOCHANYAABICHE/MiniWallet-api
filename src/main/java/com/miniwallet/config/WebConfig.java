package com.miniwallet.config;

import com.miniwallet.shared.web.IdempotencyHeaders;
import com.miniwallet.shared.web.RequestIdFilter;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final CorsProperties cors;

    public WebConfig(CorsProperties cors) {
        this.cors = cors;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(cors.allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "OPTIONS")
                .allowedHeaders("Content-Type", IdempotencyHeaders.KEY, RequestIdFilter.HEADER)
                .exposedHeaders(IdempotencyHeaders.REPLAYED, "Location", RequestIdFilter.HEADER);
    }
}
