package com.rcosentino.oracleaibridge.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "oracle-ai-bridge.db")
public class OracleProperties {

    /** JDBC URL, e.g. jdbc:oracle:thin:@//host:1521/service */
    private String url;

    /** DB username, same as used in Toad */
    private String username;

    /**
     * DB password from environment variable ORACLE_PASSWORD.
     * Never logged or returned in API responses.
     */
    private String password;

    /** Max seconds a query may run before cancellation */
    private int queryTimeoutSeconds = 30;

    /**
     * Optional key of the active connection profile in the JSON file.
     * When set, this takes precedence over url/username/password.
     */
    private String activeConnection;

    /**
     * Path to JSON file containing multiple Oracle connection profiles.
     * Used only when activeConnection is set.
     */
    private String connectionsFile = "./config/oracle-connections.json";

    /** True if direct URL/username/password are all provided */
    public boolean isConfigured() {
        return url != null && !url.isBlank()
                && username != null && !username.isBlank()
                && password != null && !password.isBlank();
    }

    public boolean hasActiveConnection() {
        return activeConnection != null && !activeConnection.isBlank();
    }
}
