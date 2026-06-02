package com.rcosentino.oracleaibridge.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.rcosentino.oracleaibridge.config.AuditProperties;
import com.rcosentino.oracleaibridge.model.DataMode;
import com.rcosentino.oracleaibridge.model.PendingOperation;
import com.rcosentino.oracleaibridge.model.QueryResult;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/**
 * Writes structured audit events to a local JSON Lines file.
 *
 * Each line in the file is a single JSON object representing one event.
 * The file is opened in append mode so it survives application restarts.
 *
 * Security guarantees:
 *  - Passwords are never referenced.
 *  - SQL is stored only as: (a) first 120 chars preview, (b) SHA-256 hash.
 *  - Result data rows are never written (only column names and row count).
 *  - Failures in audit writing never propagate to the caller (logged but swallowed).
 */
@Slf4j
@Service
public class AuditLogService {

    private static final int SQL_PREVIEW_MAX = 120;

    private final AuditProperties props;
    private final ObjectMapper mapper;
    private PrintWriter writer;  // lazy-initialized, guarded by synchronized

    public AuditLogService(AuditProperties props) {
        this.props = props;
        this.mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    // =========================================================================
    // Public log methods — one per lifecycle event
    // =========================================================================

    public void logRequested(PendingOperation op) {
        write(buildEvent(AuditEventType.OPERATION_REQUESTED, op, null, null));
    }

    public void logApproved(PendingOperation op) {
        write(buildEvent(AuditEventType.OPERATION_APPROVED, op, null, null));
    }

    public void logRejected(PendingOperation op) {
        write(buildEvent(AuditEventType.OPERATION_REJECTED, op, null, null));
    }

    public void logCancelled(PendingOperation op) {
        write(buildEvent(AuditEventType.OPERATION_CANCELLED, op, null, null));
    }

    public void logExecuted(PendingOperation op, QueryResult result) {
        write(buildEvent(AuditEventType.OPERATION_EXECUTED, op, result, null));
    }

    public void logFailed(PendingOperation op, String reason) {
        write(buildEvent(AuditEventType.OPERATION_FAILED, op, null, reason));
    }

    // =========================================================================
    // Private — event builder
    // =========================================================================

    private AuditEvent buildEvent(
            AuditEventType eventType,
            PendingOperation op,
            QueryResult result,
            String overrideError) {

        String sql = effectiveSql(op);

        AuditEvent.AuditEventBuilder b = AuditEvent.builder()
                .timestamp(Instant.now())
                .eventType(eventType)
                .operationId(op.getId())
                .requester(op.getRequester())
                .decidedBy(op.getApprovedBy())
                .operationType(op.getOperationType())
                .dataMode(op.getDataMode())
                .riskLevel(op.getRiskLevel())
                .status(op.getStatus())
                .sqlHash(hashSql(sql))
                .sqlPreview(previewSql(sql))
                .warnings(warningsFrom(op))
                .errorMessage(overrideError != null ? overrideError : op.getErrorMessage());

        // Attach result metadata (never row values)
        if (result != null) {
            b.rowCount(result.rowCount())
             .resultTruncated(result.truncated())
             .executionMillis(result.executionMillis());

            boolean includeColumns = op.getDataMode() != DataMode.DATI_REALI
                    || props.isLogRealDataResults();
            if (includeColumns) {
                b.resultColumns(result.columns());
            }
        }

        return b.build();
    }

    // =========================================================================
    // Private — file writing (thread-safe)
    // =========================================================================

    private synchronized void write(AuditEvent event) {
        if (!props.isEnabled()) return;
        try {
            ensureWriter();
            writer.println(mapper.writeValueAsString(event));
            writer.flush();
        } catch (Exception e) {
            // Audit failures must never propagate — log and continue
            log.error("Failed to write audit event type={} operationId={}",
                    event.eventType(), event.operationId(), e);
        }
    }

    private void ensureWriter() throws IOException {
        if (writer != null) return;

        Path path = Paths.get(props.getFilePath());
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        FileOutputStream fos = new FileOutputStream(path.toFile(), true); // append
        writer = new PrintWriter(
                new BufferedWriter(new OutputStreamWriter(fos, StandardCharsets.UTF_8)));

        log.info("Audit log initialized — path={}", path.toAbsolutePath());
    }

    @PreDestroy
    public synchronized void close() {
        if (writer != null) {
            writer.flush();
            writer.close();
            log.info("Audit log closed");
        }
    }

    // =========================================================================
    // Private — helpers
    // =========================================================================

    /** Returns the SQL that was actually approved (or the original if no override). */
    private String effectiveSql(PendingOperation op) {
        String approved = op.getApprovedSql();
        return (approved != null && !approved.isBlank()) ? approved : op.getSql();
    }

    /** First SQL_PREVIEW_MAX chars of the SQL with newlines collapsed. */
    private String previewSql(String sql) {
        if (sql == null) return null;
        String collapsed = sql.replaceAll("\\s+", " ").trim();
        if (collapsed.length() <= SQL_PREVIEW_MAX) return collapsed;
        return collapsed.substring(0, SQL_PREVIEW_MAX) + "…";
    }

    /** SHA-256 of the full SQL, returned as lowercase hex. */
    private String hashSql(String sql) {
        if (sql == null) return null;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(sql.getBytes(StandardCharsets.UTF_8));
            return "sha256:" + HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return "hash-error";
        }
    }

    /** Extracts warnings from the analysis result attached to the operation. */
    private List<String> warningsFrom(PendingOperation op) {
        if (op.getAnalysisResult() == null) return null;
        List<String> w = op.getAnalysisResult().warnings();
        return (w == null || w.isEmpty()) ? null : w;
    }
}
