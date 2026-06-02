package com.rcosentino.oracleaibridge.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Restrictive CORS policy by default.
 *
 * If no allowed origins are configured, cross-origin requests are not enabled.
 * To enable explicit origins, set oracle-ai-bridge.web.cors.allowed-origins.
 */
@Configuration
public class WebHardeningConfig implements WebMvcConfigurer {

    @Value("${oracle-ai-bridge.web.cors.allowed-origins:}")
    private List<String> allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        List<String> origins = allowedOrigins == null ? List.of() : allowedOrigins.stream()
                .filter(o -> o != null && !o.isBlank())
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());

        if (origins.isEmpty()) {
            return;
        }

        registry.addMapping("/api/**")
                .allowedOrigins(origins.toArray(new String[0]))
                .allowedMethods("GET", "POST")
                .allowCredentials(false)
                .maxAge(3600);
    }
}
