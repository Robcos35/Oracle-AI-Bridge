package com.rcosentino.oracleaibridge.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for oracle-ai-bridge.audit.* properties.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "oracle-ai-bridge.audit")
public class AuditProperties {

    /** Enable or disable audit logging entirely. */
    private boolean enabled = true;

    /**
     * Path to the JSON Lines audit file.
     * Relative paths are resolved from the JVM working directory.
     * The directory is created automatically if it does not exist.
     */
    private String filePath = "./logs/audit.jsonl";

    /**
     * If false (default), real data result sets are NOT included in audit events.
     * Only row count and column names are logged.
     * Keep this false unless you have a specific compliance requirement.
     */
    private boolean logRealDataResults = false;
}
