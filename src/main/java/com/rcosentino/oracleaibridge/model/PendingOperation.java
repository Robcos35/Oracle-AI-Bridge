package com.rcosentino.oracleaibridge.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Represents an operation requested by the AI that is waiting for
 * (or has received) a human decision before being executed.
 *
 * Intentionally mutable: status and timestamps are updated as the
 * operation moves through its lifecycle.
 *
 * No JPA / persistence — stored in-memory in the approval queue.
 */
@Getter
@Setter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PendingOperation {

    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    /** Unique identifier generated at creation time. */
    @Builder.Default
    private String id = UUID.randomUUID().toString();

    /** Who submitted this operation ("claude", "codex", authenticated user id, …). */
    private String requester;

    /** What kind of operation this is. */
    private OperationType operationType;

    /** Data mode requested by the AI. */
    private DataMode dataMode;

    /**
     * The SQL string the AI wants to execute.
     * May be null for SCHEMA_INSPECTION operations.
     */
    private String sql;

    /** Plain-language description of intent, written by the AI. */
    private String description;

    /** Risk level assigned by the SQL analyser. */
    private RiskLevel riskLevel;

    /** Static analysis result (populated at submission time). */
    private SqlAnalysisResult analysisResult;

    /** Current lifecycle status. */
    @Builder.Default
    private OperationStatus status = OperationStatus.PENDING;

    /** When the AI submitted this operation. */
    @Builder.Default
    private Instant createdAt = Instant.now();

    /** When a human approved or rejected the operation (null if still pending). */
    private Instant approvedAt;

    /** When execution completed (null if not yet executed). */
    private Instant executedAt;

    /**
     * Short text preview of the result (first 3 rows), populated after execution.
     * Never the full result set.
     */
    private String resultPreview;

    /** Error message if execution failed or the operation was rejected with a reason. */
    private String errorMessage;

    /**
     * SQL actually approved and executed (may differ from {@link #sql}
     * if the human modified it at approval time).
     */
    private String approvedSql;

    /** Username of the human who made the approval decision. */
    private String approvedBy;

    /**
     * Full query result stored in memory after execution.
     * Not serialized to JSON when null.
     */
    private QueryResult queryResult;

    // ------------------------------------------------------------------
    // Convenience helpers (no business logic, just readability)
    // ------------------------------------------------------------------

    public boolean isPending()  { return status == OperationStatus.PENDING;  }
    public boolean isApproved() { return status == OperationStatus.APPROVED; }

    public boolean isTerminal() {
        return status == OperationStatus.EXECUTED
                || status == OperationStatus.FAILED
                || status == OperationStatus.REJECTED
                || status == OperationStatus.CANCELLED;
    }

    // UI helpers: formatted timestamps for Thymeleaf (Instant → locale string)
    public String getCreatedAtFormatted()  { return format(createdAt);  }
    public String getApprovedAtFormatted() { return format(approvedAt); }
    public String getExecutedAtFormatted() { return format(executedAt); }

    private String format(Instant instant) {
        if (instant == null) return "";
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault()).format(FMT);
    }
}
