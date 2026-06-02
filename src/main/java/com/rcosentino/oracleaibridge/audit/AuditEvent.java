package com.rcosentino.oracleaibridge.audit;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rcosentino.oracleaibridge.model.DataMode;
import com.rcosentino.oracleaibridge.model.OperationStatus;
import com.rcosentino.oracleaibridge.model.OperationType;
import com.rcosentino.oracleaibridge.model.RiskLevel;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * A single audit entry serialized as one JSON line in the audit log file.
 *
 * Security constraints:
 *  - sqlPreview contains only the first 120 chars of the SQL (never sensitive results).
 *  - sqlHash is a SHA-256 hex of the full SQL — allows correlation without exposing content.
 *  - password is never referenced anywhere in this record.
 *  - result data is never included (only metadata: rowCount, columns).
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditEvent(

        /** When this event occurred (UTC). */
        Instant timestamp,

        /** Which lifecycle event this represents. */
        AuditEventType eventType,

        /** The UUID of the PendingOperation this event belongs to. */
        String operationId,

        /** Who submitted this operation. */
        String requester,

        /** Who approved, rejected, or cancelled (null for OPERATION_REQUESTED). */
        String decidedBy,

        /** Type of operation (SCHEMA_INSPECTION, QUERY_EXECUTION, SQL_ANALYSIS). */
        OperationType operationType,

        /** Data mode in effect for this operation. */
        DataMode dataMode,

        /** Risk level assigned by the static analyser. */
        RiskLevel riskLevel,

        /** Current status of the operation at the time of this event. */
        OperationStatus status,

        /** SHA-256 hex of the SQL (first 16 chars shown). Allows correlation without exposing SQL. */
        String sqlHash,

        /** First 120 characters of the SQL — enough for human review, not enough to leak data. */
        String sqlPreview,

        /** Warnings produced by the static SQL analyser. */
        List<String> warnings,

        /** Error message if the event represents a failure. Never contains result data. */
        String errorMessage,

        /** Number of rows returned (for EXECUTED events). */
        Integer rowCount,

        /** Column names returned (for EXECUTED events). Never includes row values. */
        List<String> resultColumns,

        /** Whether the result was truncated at maxRows. */
        Boolean resultTruncated,

        /** Execution time in milliseconds (for EXECUTED events). */
        Long executionMillis
) {}
