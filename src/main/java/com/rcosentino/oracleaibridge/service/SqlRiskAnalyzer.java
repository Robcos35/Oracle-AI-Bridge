package com.rcosentino.oracleaibridge.service;

import com.rcosentino.oracleaibridge.model.DataMode;
import com.rcosentino.oracleaibridge.model.RiskLevel;
import com.rcosentino.oracleaibridge.model.SqlAnalysisResult;
import com.rcosentino.oracleaibridge.security.SensitiveColumnDetector;
import com.rcosentino.oracleaibridge.security.SqlClassifier;
import com.rcosentino.oracleaibridge.security.SqlClassifier.Classification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Orchestrates SQL analysis: classification + sensitive column detection + risk scoring.
 *
 * No SQL is ever executed. All analysis is static.
 *
 * Risk levels:
 *   CRITICAL — DDL, DML, procedural SQL, multiple statements, or unknown type
 *   HIGH     — SELECT with sensitive columns OR no WHERE clause, under DATI_REALI
 *   MEDIUM   — SELECT with sensitive columns, or broad SELECT, or DATI_REALI
 *   LOW      — SELECT with WHERE, no sensitive columns, non-real data mode
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SqlRiskAnalyzer {

    private final SqlClassifier classifier;
    private final SensitiveColumnDetector sensitiveDetector;

    // Best-effort table name extraction: FROM t, JOIN t, INTO t, UPDATE t
    private static final Pattern TABLE_PATTERN = Pattern.compile(
            "\\b(?:FROM|JOIN|INTO|UPDATE)\\s+([\\w$#.]+)",
            Pattern.CASE_INSENSITIVE);

    /**
     * Analyzes a SQL string in the context of the requested DataMode.
     *
     * @param sql      the SQL submitted by the AI (not executed)
     * @param dataMode the data mode the AI is requesting
     * @return a complete SqlAnalysisResult
     */
    public SqlAnalysisResult analyze(String sql, DataMode dataMode) {
        if (sql == null || sql.isBlank()) {
            return blockedResult("UNKNOWN", "Empty or null SQL", List.of("SQL is empty or null"));
        }

        Classification cls = classifier.classify(sql);
        List<String> sensitiveColumns = sensitiveDetector.detect(sql);
        boolean hasSensitive = !sensitiveColumns.isEmpty();
        List<String> tables = extractTables(sql);
        List<String> warnings = new ArrayList<>();

        log.debug("SQL analysis — type={} dml={} ddl={} proc={} multi={} sensitive={}",
                cls.statementType(), cls.isDml(), cls.isDdl(),
                cls.isProcedural(), cls.hasMultipleStatements(), sensitiveColumns);

        // --- CRITICAL: block outright ---
        if (cls.hasMultipleStatements()) {
            warnings.add("Multiple SQL statements detected — only single statements are allowed");
            return blockedResult(cls.statementType().name(), "Multiple statements detected", warnings);
        }
        if (cls.isDdl()) {
            warnings.add("DDL statement (" + cls.statementType() + ") is not allowed");
            return blockedResult(cls.statementType().name(), "DDL is not permitted", warnings);
        }
        if (cls.isDml()) {
            warnings.add("DML statement (" + cls.statementType() + ") is not allowed — read-only access only");
            return blockedResult(cls.statementType().name(), "DML is not permitted", warnings);
        }
        if (cls.isProcedural()) {
            warnings.add("Procedural SQL (" + cls.statementType() + ") is not allowed");
            return blockedResult(cls.statementType().name(), "Procedural SQL is not permitted", warnings);
        }
        if (cls.statementType() == SqlClassifier.StatementType.UNKNOWN) {
            warnings.add("Unrecognised statement type — cannot assess safety");
            return blockedResult("UNKNOWN", "Unknown statement type", warnings);
        }

        // --- From here: statement is SELECT ---

        if (hasSensitive) {
            warnings.add("References sensitive column(s): " + sensitiveColumns);
        }
        if (!cls.hasWhereClause()) {
            warnings.add("No WHERE clause — query may return an unbounded result set");
        }
        if (dataMode == DataMode.DATI_REALI) {
            warnings.add("Data mode is DATI_REALI — will expose real data if approved");
        }

        RiskLevel risk = computeRisk(cls, hasSensitive, dataMode);
        String summary = buildSummary(risk, cls, hasSensitive, dataMode);

        return SqlAnalysisResult.builder()
                .statementType(cls.statementType().name())
                .riskLevel(risk)
                .readOnly(true)
                .containsDml(false)
                .containsDdl(false)
                .containsProcedural(false)
                .multipleStatements(false)
                .hasWhereClause(cls.hasWhereClause())
                .referencedTables(tables)
                .sensitiveColumns(sensitiveColumns)
                .containsSensitiveColumns(hasSensitive)
                .warnings(List.copyOf(warnings))
                .blocked(false)
                .summary(summary)
                .build();
    }

    // -------------------------------------------------------------------------
    // Risk computation
    // -------------------------------------------------------------------------

    private RiskLevel computeRisk(Classification cls, boolean hasSensitive, DataMode mode) {
        // HIGH: real data + (sensitive columns OR no WHERE filter)
        if (mode == DataMode.DATI_REALI && (hasSensitive || !cls.hasWhereClause())) {
            return RiskLevel.HIGH;
        }
        // MEDIUM: sensitive columns present, or no WHERE, or real data mode
        if (hasSensitive || !cls.hasWhereClause() || mode == DataMode.DATI_REALI) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    private String buildSummary(RiskLevel risk, Classification cls, boolean hasSensitive, DataMode mode) {
        return switch (risk) {
            case LOW    -> "SELECT with filter, no sensitive columns — low risk";
            case MEDIUM -> hasSensitive
                    ? "Query references sensitive PII columns"
                    : (mode == DataMode.DATI_REALI ? "Real data mode requested" : "Broad SELECT without WHERE filter");
            case HIGH   -> "Real data mode with sensitive columns or unbounded query";
            case CRITICAL -> "Blocked statement type";
        };
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private SqlAnalysisResult blockedResult(String statementType, String summary, List<String> warnings) {
        return SqlAnalysisResult.builder()
                .statementType(statementType)
                .riskLevel(RiskLevel.CRITICAL)
                .readOnly(false)
                .containsDml(warnings.stream().anyMatch(w -> w.contains("DML")))
                .containsDdl(warnings.stream().anyMatch(w -> w.contains("DDL")))
                .containsProcedural(warnings.stream().anyMatch(w -> w.contains("Procedural")))
                .multipleStatements(warnings.stream().anyMatch(w -> w.contains("Multiple")))
                .hasWhereClause(false)
                .referencedTables(List.of())
                .sensitiveColumns(List.of())
                .containsSensitiveColumns(false)
                .warnings(List.copyOf(warnings))
                .blocked(true)
                .summary(summary)
                .build();
    }

    /** Extracts table names referenced in FROM, JOIN, INTO, UPDATE clauses. */
    private List<String> extractTables(String sql) {
        List<String> tables = new ArrayList<>();
        Matcher m = TABLE_PATTERN.matcher(sql);
        while (m.find()) {
            String name = m.group(1).toUpperCase();
            // Skip Oracle hints and keywords that can follow these tokens
            if (!name.matches("SELECT|WHERE|SET|VALUES|DUAL|\\(.*")) {
                if (!tables.contains(name)) {
                    tables.add(name);
                }
            }
        }
        return List.copyOf(tables);
    }
}
