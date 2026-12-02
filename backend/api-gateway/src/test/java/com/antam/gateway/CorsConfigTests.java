package com.antam.gateway;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigTests {
    @Test
    void allowsConfiguredOriginsAndCredentialsForApiRequests() {
        var origins = List.of("http://localhost:5173", "https://example.com");
        var registry = new InspectableCorsRegistry();

        new CorsConfig(origins).addCorsMappings(registry);

        var cors = registry.configurations().get("/**");
        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins()).containsExactlyElementsOf(origins);
        assertThat(cors.getAllowCredentials()).isTrue();
        assertThat(cors.getAllowedMethods()).contains("GET", "POST", "OPTIONS");
        assertThat(cors.getAllowedHeaders()).contains("Authorization", "Idempotency-Key");
    }

    private static class InspectableCorsRegistry extends CorsRegistry {
        Map<String, CorsConfiguration> configurations() {
            return getCorsConfigurations();
        }
    }
}
