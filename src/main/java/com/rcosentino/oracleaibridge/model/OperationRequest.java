package com.rcosentino.oracleaibridge.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

/**
 * Request body for POST /api/operations/request.
 *
 * Submitted by the AI (or a human testing the system) to enter a new
 * operation into the approval queue.
 */
@Builder
public record OperationRequest(

        /** Who is submitting this operation (e.g. "claude", "codex"). */
        @NotBlank
        String requester,

        /** Type of operation being requested. */
        @NotNull
        OperationType operationType,

        /** Data mode requested for this operation. */
        @NotNull
        DataMode dataMode,

        /**
         * SQL to execute. Required for QUERY_EXECUTION.
         * May be null for SCHEMA_INSPECTION.
         */
        String sql,

        /** Plain-language description of what the AI is trying to achieve. */
        @NotBlank
        String description
) {}
