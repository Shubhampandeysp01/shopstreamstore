package com.shopstream.store.config;

import org.springframework.context.annotation.Configuration;
import java.util.Arrays;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final StoreProperties properties;

    public WebConfig(StoreProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] origins = Arrays.stream(properties.frontendOrigin().split(","))
                .map(String::trim).filter(origin -> !origin.isEmpty()).toArray(String[]::new);
        registry.addMapping("/**").allowedOrigins(origins)
                .allowedMethods("GET", "POST", "OPTIONS").allowedHeaders("*");
    }
}
