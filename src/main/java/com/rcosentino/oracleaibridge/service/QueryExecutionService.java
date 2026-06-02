package com.rcosentino.oracleaibridge.service;

import com.rcosentino.oracleaibridge.approval.ApprovalQueueService;
import com.rcosentino.oracleaibridge.audit.AuditLogService;
import com.rcosentino.oracleaibridge.config.OracleProperties;
import com.rcosentino.oracleaibridge.config.QueryProperties;
import com.rcosentino.oracleaibridge.model.DataMode;
import com.rcosentino.oracleaibridge.model.OperationStatus;
import com.rcosentino.oracleaibridge.model.PendingOperation;
import com.rcosentino.oracleaibridge.model.QueryResult;
import com.rcosentino.oracleaibridge.model.SqlAnalysisResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Executes approved operations against the Oracle database.
 *
 * Safety rules (enforced at runtime, after any static analysis):
 *  1. Operation must be in APPROVED status.
 *  2. DataMode SCHEMA_ONLY -> execution rejected.
 *  3. SQL is re-validated (readOnly check) before execution.
 *  4. Query timeout is applied via setQueryTimeout().
 *  5. Row limit is applied via setMaxRows().
 *  6. DataMode DATI_MOCK -> result is anonymized by MockDataService.
 *  7. DataMode DATI_REALI -> real data returned (requires approval).
 *
 * No DML or DDL is ever executed.
 */
@Slf4j
@Service
public class QueryExecutionService {

    private final ApprovalQueueService queueService;
    private final SqlRiskAnalyzer riskAnalyzer;
    private final MockDataService mockDataService;
    private final AuditLogService auditLogService;
    private final OracleProperties oracleProperties;
    private final QueryProperties queryProperties;
    private final JdbcTemplate jdbc;
    private final boolean available;

    @Autowired
    public QueryExecutionService(
            ApprovalQueueService queueService,
            SqlRiskAnalyzer riskAnalyzer,
            MockDataService mockDataService,
            AuditLogService auditLogService,
            OracleProperties oracleProperties,
            QueryProperties queryProperties,
            @Autowired(required = false) DataSource dataSource) {

        this.queueService = queueService;
        this.riskAnalyzer = riskAnalyzer;
        this.mockDataService = mockDataService;
        this.auditLogService = auditLogService;
        this.oracleProperties = oracleProperties;
        this.queryProperties = queryProperties;

        if (dataSource != null) {
            this.jdbc = new JdbcTemplate(dataSource);
            this.available = true;
        } else {
            this.jdbc = null;
            this.available = false;
        }
    }

    /**
     * Executes an approved operation and returns the QueryResult.
     *
     * On success: operation status -> EXECUTED, queryResult and resultPreview are set.
     * On failure: operation status -> FAILED, errorMessage is set.
     */
    public QueryResult execute(String operationId) {
        PendingOperation op = queueService.findById(operationId)
                .orElseThrow(() -> new NoSuchElementException("Operation not found: " + operationId));

        if (op.getStatus() != OperationStatus.APPROVED) {
            throw new IllegalStateException(
                    "Cannot execute: operation " + operationId +
                    " is not APPROVED (current status: " + op.getStatus() + ")");
        }

        if (op.getDataMode() == DataMode.SCHEMA_ONLY) {
            return failOperation(op, "SCHEMA_ONLY mode: data query execution is not permitted");
        }

        if (!available) {
            return failOperation(op, "DataSource not configured - set ORACLE_URL, ORACLE_USERNAME, ORACLE_PASSWORD");
        }

        String sql = resolvedSql(op);
        if (sql == null || sql.isBlank()) {
            return failOperation(op, "No SQL to execute");
        }

        SqlAnalysisResult safety = riskAnalyzer.analyze(sql, op.getDataMode());
        if (safety.blocked() || !safety.readOnly()) {
            return failOperation(op, "SQL failed safety re-check: " + safety.summary());
        }

        long start = System.currentTimeMillis();
        QueryResult result;
        try {
            result = doExecute(sql, op.getDataMode(), start);
        } catch (Exception e) {
            log.error("Query execution error - operationId={}", operationId, e);
            return failOperation(op, synthesizeError(e));
        }

        if (op.getDataMode() == DataMode.DATI_MOCK) {
            result = mockDataService.anonymize(result);
        }

        op.setStatus(OperationStatus.EXECUTED);
        op.setExecutedAt(Instant.now());
        op.setQueryResult(result);
        op.setResultPreview(buildPreview(result));

        auditLogService.logExecuted(op, result);

        log.info("Query executed - operationId={} rows={} ms={} mode={} sqlHash={}",
                operationId, result.rowCount(), result.executionMillis(), op.getDataMode(), hashSql(sql));

        return result;
    }

    private QueryResult doExecute(String sql, DataMode mode, long start) {
        int maxRows = Math.min(queryProperties.getDefaultMaxRows(), queryProperties.getHardMaxRows());
        int timeout = oracleProperties.getQueryTimeoutSeconds();

        List<String> columns = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        boolean[] truncated = {false};

        jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement(
                    sql, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY);
            ps.setQueryTimeout(timeout);
            ps.setMaxRows(maxRows + 1);
            return ps;
        }, rs -> {
            if (columns.isEmpty()) {
                ResultSetMetaData meta = rs.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    columns.add(meta.getColumnLabel(i));
                }
            }
            if (rows.size() >= maxRows) {
                truncated[0] = true;
                return;
            }

            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 0; i < columns.size(); i++) {
                row.put(columns.get(i), extractValue(rs, i + 1));
            }
            rows.add(row);
        });

        long elapsed = System.currentTimeMillis() - start;

        return QueryResult.builder()
                .columns(List.copyOf(columns))
                .rows(List.copyOf(rows))
                .rowCount(rows.size())
                .truncated(truncated[0])
                .dataMode(mode)
                .executedSql(sql)
                .executionMillis(elapsed)
                .build();
    }

    private Object extractValue(ResultSet rs, int col) throws SQLException {
        Object value = rs.getObject(col);
        if (rs.wasNull() || value == null) {
            return null;
        }

        if (value instanceof Clob clob) {
            try {
                long len = clob.length();
                String text = clob.getSubString(1, (int) Math.min(len, 2000));
                return len > 2000 ? text + " ...[truncated]" : text;
            } catch (SQLException e) {
                return "[CLOB]";
            }
        }
        if (value instanceof Blob) {
            return "[BLOB]";
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().toString();
        }
        return value;
    }

    private String resolvedSql(PendingOperation op) {
        String approved = op.getApprovedSql();
        return (approved != null && !approved.isBlank()) ? approved : op.getSql();
    }

    private QueryResult failOperation(PendingOperation op, String reason) {
        op.setStatus(OperationStatus.FAILED);
        op.setExecutedAt(Instant.now());
        op.setErrorMessage(reason);

        QueryResult err = QueryResult.error(reason);
        op.setQueryResult(err);

        auditLogService.logFailed(op, reason);
        log.warn("Execution failed - operationId={} reason={}", op.getId(), reason);

        return err;
    }

    private String synthesizeError(Exception e) {
        SQLException se = findSQLException(e);
        if (se != null) {
            return switch (se.getErrorCode()) {
                case 942 -> "Table or view does not exist (ORA-00942)";
                case 1017 -> "Authentication failed";
                case 17002 -> "Network I/O error - check VPN/connectivity";
                default -> "Oracle error " + se.getErrorCode();
            };
        }
        return "Unexpected execution error";
    }

    private String buildPreview(QueryResult result) {
        if (result.rows() == null || result.rows().isEmpty()) {
            return "0 righe restituite";
        }
        int n = Math.min(3, result.rows().size());
        StringBuilder sb = new StringBuilder();
        sb.append(result.rowCount()).append(" righe");
        if (result.truncated()) {
            sb.append(" (troncato a ").append(queryProperties.getDefaultMaxRows()).append(")");
        }
        sb.append(" | ").append(result.executionMillis()).append(" ms\n");
        sb.append("Colonne: ").append(result.columns()).append("\n");
        for (int i = 0; i < n; i++) {
            sb.append(result.rows().get(i)).append("\n");
        }
        return sb.toString();
    }

    private SQLException findSQLException(Throwable t) {
        Throwable cur = t;
        while (cur != null) {
            if (cur instanceof SQLException se) {
                return se;
            }
            cur = cur.getCause();
        }
        return null;
    }

    private String hashSql(String sql) {
        if (sql == null) {
            return "none";
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(sql.getBytes(StandardCharsets.UTF_8));
            return "sha256:" + HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            return "hash-error";
        }
    }
}
