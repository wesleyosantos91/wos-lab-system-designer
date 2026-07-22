package io.github.wesleyosantos91.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "application.gateway")
public record GatewayProperties(@DefaultValue("http://localhost:9091") String baseUrl) {
}
