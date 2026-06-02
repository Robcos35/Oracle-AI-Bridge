package com.rcosentino.oracleaibridge.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Configuration
public class OracleDataSourceConfig {

    private final ObjectMapper objectMapper;

    public OracleDataSourceConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Creates Oracle DataSource when either:
     * 1) direct env-based credentials are set, or
     * 2) an active JSON connection profile is configured.
     */
    @Bean
    @ConditionalOnExpression(
            "('${ORACLE_URL:}'.trim().length() > 0 and " +
            " '${ORACLE_USERNAME:}'.trim().length() > 0 and " +
            " '${ORACLE_PASSWORD:}'.trim().length() > 0) or " +
            " '${oracle-ai-bridge.db.active-connection:}'.trim().length() > 0")
    public DataSource oracleDataSource(OracleProperties props) {

        ResolvedConnection c = resolveConnection(props);

        log.info("Configuring Oracle DataSource - source={} profile={} url={} user={}",
                c.source(), c.profileName(), c.url(), c.username());
        // Password intentionally omitted from logs

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(c.url());
        config.setUsername(c.username());
        config.setPassword(c.password());

        // Small pool, bridge is not a high-throughput service
        config.setMaximumPoolSize(5);
        config.setMinimumIdle(1);

        // Timeouts
        config.setConnectionTimeout(15_000);
        config.setValidationTimeout(5_000);
        config.setIdleTimeout(300_000);

        // Oracle-specific connectivity test
        config.setConnectionTestQuery("SELECT 1 FROM DUAL");

        config.setPoolName("OracleAiBridgePool");
        config.addDataSourceProperty("oracle.jdbc.fanEnabled", "false");

        return new HikariDataSource(config);
    }

    private ResolvedConnection resolveConnection(OracleProperties props) {
        if (props.hasActiveConnection()) {
            return resolveFromJsonProfile(props);
        }
        if (props.isConfigured()) {
            return new ResolvedConnection(
                    props.getUrl().trim(),
                    props.getUsername().trim(),
                    props.getPassword(),
                    "env",
                    "direct");
        }
        throw new IllegalStateException(
                "Oracle config missing. Set ORACLE_URL/ORACLE_USERNAME/ORACLE_PASSWORD " +
                "or configure oracle-ai-bridge.db.active-connection with JSON profiles.");
    }

    private ResolvedConnection resolveFromJsonProfile(OracleProperties props) {
        Path jsonPath = Paths.get(props.getConnectionsFile()).toAbsolutePath().normalize();
        if (!Files.exists(jsonPath)) {
            throw new IllegalStateException("Connections JSON file not found: " + jsonPath);
        }

        ConnectionsDocument doc;
        try {
            doc = objectMapper.readValue(jsonPath.toFile(), ConnectionsDocument.class);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read connections JSON: " + jsonPath, e);
        }

        String key = props.getActiveConnection() != null ? props.getActiveConnection().trim() : "";
        if (key.isBlank() && doc.activeConnection() != null) {
            key = doc.activeConnection().trim();
        }
        if (key.isBlank()) {
            throw new IllegalStateException("Active connection key is blank.");
        }

        Map<String, ConnectionProfile> connections = doc.connections();
        if (connections == null || connections.isEmpty()) {
            throw new IllegalStateException("No connections found in JSON file: " + jsonPath);
        }

        ConnectionProfile profile = connections.get(key);
        if (profile == null) {
            String available = connections.keySet().stream().sorted().collect(Collectors.joining(", "));
            throw new IllegalStateException(
                    "Connection profile not found: " + key + ". Available: [" + available + "]");
        }

        String url = normalizeRequired(profile.url(), "url", key);
        String username = normalizeRequired(profile.username(), "username", key);
        String password = normalizeRequired(profile.password(), "password", key);

        return new ResolvedConnection(url, username, password, "json", key);
    }

    private String normalizeRequired(String value, String field, String key) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing " + field + " for connection profile: " + key);
        }
        return value.trim();
    }

    private record ResolvedConnection(
            String url,
            String username,
            String password,
            String source,
            String profileName
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ConnectionsDocument(
            String activeConnection,
            Map<String, ConnectionProfile> connections
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ConnectionProfile(
            String url,
            String username,
            String password
    ) {}
}
