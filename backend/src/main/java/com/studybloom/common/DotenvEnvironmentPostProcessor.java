package com.studybloom.common;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads local `.env` key-value pairs as lowest-precedence fallback properties so
 * developers running `mvn spring-boot:run` locally can use `.env` without manual shell exports,
 * while real OS environment variables and test profiles always take precedence.
 */
public class DotenvEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.matchesProfiles("test")) {
            return;
        }
        Map<String, Object> loaded = new LinkedHashMap<>();
        for (Path candidate : List.of(Path.of(".env"), Path.of("../.env"))) {
            if (Files.isRegularFile(candidate)) {
                readDotenv(candidate, loaded, environment);
            }
        }
        if (!loaded.isEmpty()) {
            environment.getPropertySources().addLast(new MapPropertySource("studybloomDotenv", loaded));
        }
    }

    private void readDotenv(Path path, Map<String, Object> target, ConfigurableEnvironment env) {
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("export ")) {
                    line = line.substring(7).trim();
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                if ((value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2)
                        || (value.startsWith("'") && value.endsWith("'") && value.length() >= 2)) {
                    value = value.substring(1, value.length() - 1);
                }
                if (!key.isEmpty() && !value.isEmpty() && !env.containsProperty(key)) {
                    target.putIfAbsent(key, value);
                }
            }
        } catch (IOException ignored) {
            // Optional local file
        }
    }
}
