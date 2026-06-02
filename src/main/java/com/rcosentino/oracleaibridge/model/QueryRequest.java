package com.rcosentino.oracleaibridge.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

/**
 * Represents a query request submitted by the AI (via MCP tool).
 *
 * This object enters the approval queue and is not executed
 * until a human explicitly approves it.
 */
@Builder
public record QueryRequest(

        /** Free text describing the intent of the query (from the AI). */
        @NotBlank
        String description,

        /** The SQL string the AI wants to run. Must be SELECT only. */
        @NotBlank
        String sql,

        /** Data access mode requested by the AI. */
        @NotNull
        DataMode dataMode,

        /** Logical identifier of the requester (e.g. "claude", "codex", "user"). */
        @NotBlank
        String requester,

        /**
         * Maximum number of rows the caller is interested in.
         * Will be capped by hard-max-rows from config.
         */
        Integer maxRows
) {}
