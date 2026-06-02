package com.rcosentino.oracleaibridge.model;

import lombok.Builder;
import java.util.List;

/**
 * Complete result of static SQL analysis.
 *
 * Produced by SqlRiskAnalyzer and stored inside a PendingOperation.
 * Also used as the basis for the API response (SqlAnalysisResponse).
 *
 * Analysis is purely syntactic/heuristic — no query is ever executed.
 */
@Builder
public record SqlAnalysisResult(

        /** Overall risk classification. */
        RiskLevel riskLevel,

        /** Raw statement type: SELECT, INSERT, UPDATE, DELETE, CREATE, DROP, etc. */
        String statementType,

        /** True if the statement is a plain SELECT (no INSERT/UPDATE/DELETE/DDL). */
        boolean readOnly,

        /** True if DML (INSERT, UPDATE, DELETE, MERGE) was detected. */
        boolean containsDml,

        /** True if DDL (CREATE, ALTER, DROP, TRUNCATE) was detected. */
        boolean containsDdl,

        /** True if procedural SQL (EXECUTE, CALL, BEGIN, DECLARE) was detected. */
        boolean containsProcedural,

        /** True if multiple statements were detected (e.g. multiple semicolons). */
        boolean multipleStatements,

        /** True if the statement contains a WHERE clause or equivalent filter. */
        boolean hasWhereClause,

        /** Table/view names referenced in the SQL (best-effort parse). */
        List<String> referencedTables,

        /** Sensitive column names found in the SQL text. */
        List<String> sensitiveColumns,

        /** True if at least one sensitive column was found. */
        boolean containsSensitiveColumns,

        /** Human-readable warnings explaining the risk classification. */
        List<String> warnings,

        /** True if this SQL must be blocked outright (CRITICAL risk). */
        boolean blocked,

        /** Short explanation shown to the human reviewer. */
        String summary
) {}
