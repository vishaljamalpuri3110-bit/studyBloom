package com.studybloom.common;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final JdbcTemplate jdbcTemplate;
    private final AppProperties appProperties;

    public HealthController(JdbcTemplate jdbcTemplate, AppProperties appProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.appProperties = appProperties;
    }

    @GetMapping
    public Map<String, Object> health() {
        Integer dbCheck = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        boolean aiConfigured = isConfiguredKey(appProperties.ai() != null ? appProperties.ai().geminiApiKey() : null);
        boolean jdoodleConfigured = isConfiguredKey(appProperties.jdoodle() != null ? appProperties.jdoodle().clientId() : null)
                && isConfiguredKey(appProperties.jdoodle() != null ? appProperties.jdoodle().clientSecret() : null);
        return Map.of(
                "status", (dbCheck != null && dbCheck == 1) ? "UP" : "DEGRADED",
                "database", (dbCheck != null && dbCheck == 1) ? "CONNECTED" : "UNAVAILABLE",
                "aiConfigured", aiConfigured,
                "jdoodleConfigured", jdoodleConfigured,
                "timestamp", Instant.now().toString()
        );
    }

    private static boolean isConfiguredKey(String value) {
        return value != null && !value.isBlank() && !value.trim().startsWith("your_");
    }
}
