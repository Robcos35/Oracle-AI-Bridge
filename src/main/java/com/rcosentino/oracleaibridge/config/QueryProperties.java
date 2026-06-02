package com.rcosentino.oracleaibridge.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for oracle-ai-bridge.query.* properties.
 *
 * Enforces hard limits on query execution — these cannot be overridden
 * by the AI at runtime.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "oracle-ai-bridge.query")
public class QueryProperties {

    /** Default number of rows returned per query if the caller does not specify. */
    private int defaultMaxRows = 100;

    /**
     * Absolute maximum rows that can be returned regardless of caller request.
     * Prevents the AI from bypassing the default by requesting a large limit.
     */
    private int hardMaxRows = 1000;

    /** DML is always disabled; present for auditability. */
    private boolean allowDml = false;

    /** DDL is always disabled; present for auditability. */
    private boolean allowDdl = false;
}
