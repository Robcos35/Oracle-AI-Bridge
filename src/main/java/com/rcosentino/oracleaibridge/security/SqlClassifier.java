package com.rcosentino.oracleaibridge.security;

import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Classifies a SQL string by its statement type and structural properties.
 *
 * Uses pure string/regex heuristics — no SQL parser library required.
 * Input is never executed.
 */
@Component
public class SqlClassifier {

    // -------------------------------------------------------------------------
    // Known statement types
    // -------------------------------------------------------------------------

    public enum StatementType {
        SELECT,
        INSERT, UPDATE, DELETE, MERGE,           // DML
        CREATE, ALTER, DROP, TRUNCATE,           // DDL
        EXECUTE, CALL, BEGIN, DECLARE,           // Procedural / PL-SQL
        UNKNOWN
    }

    private static final Set<StatementType> DML_TYPES = Set.of(
            StatementType.INSERT, StatementType.UPDATE,
            StatementType.DELETE, StatementType.MERGE);

    private static final Set<StatementType> DDL_TYPES = Set.of(
            StatementType.CREATE, StatementType.ALTER,
            StatementType.DROP, StatementType.TRUNCATE);

    private static final Set<StatementType> PROCEDURAL_TYPES = Set.of(
            StatementType.EXECUTE, StatementType.CALL,
            StatementType.BEGIN, StatementType.DECLARE);

    // Matches the first meaningful word (skips leading whitespace and comments)
    private static final Pattern FIRST_TOKEN = Pattern.compile(
            "^\\s*([A-Za-z]+)", Pattern.MULTILINE);

    // WHERE clause detection (rough but sufficient for risk heuristics)
    private static final Pattern WHERE_CLAUSE = Pattern.compile(
            "\\bWHERE\\b", Pattern.CASE_INSENSITIVE);

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    public Classification classify(String rawSql) {
        if (rawSql == null || rawSql.isBlank()) {
            return new Classification(StatementType.UNKNOWN, false, false, false, false);
        }

        String stripped = stripComments(rawSql).trim();
        StatementType type = detectStatementType(stripped);
        boolean multipleStmts = detectMultipleStatements(rawSql);
        boolean hasWhere = WHERE_CLAUSE.matcher(stripped).find();

        return new Classification(
                type,
                DML_TYPES.contains(type),
                DDL_TYPES.contains(type),
                PROCEDURAL_TYPES.contains(type),
                multipleStmts,
                hasWhere
        );
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private StatementType detectStatementType(String sql) {
        var matcher = FIRST_TOKEN.matcher(sql);
        if (!matcher.find()) return StatementType.UNKNOWN;
        String token = matcher.group(1).toUpperCase();
        return switch (token) {
            case "SELECT"   -> StatementType.SELECT;
            case "INSERT"   -> StatementType.INSERT;
            case "UPDATE"   -> StatementType.UPDATE;
            case "DELETE"   -> StatementType.DELETE;
            case "MERGE"    -> StatementType.MERGE;
            case "CREATE"   -> StatementType.CREATE;
            case "ALTER"    -> StatementType.ALTER;
            case "DROP"     -> StatementType.DROP;
            case "TRUNCATE" -> StatementType.TRUNCATE;
            case "EXECUTE", "EXEC" -> StatementType.EXECUTE;
            case "CALL"     -> StatementType.CALL;
            case "BEGIN"    -> StatementType.BEGIN;
            case "DECLARE"  -> StatementType.DECLARE;
            default         -> StatementType.UNKNOWN;
        };
    }

    private boolean detectMultipleStatements(String sql) {
        // Hard rule:
        // - no semicolon outside string literals, except an optional trailing ';'
        //   (with only whitespace after it)
        boolean inSingleQuote = false;
        int semicolonIndex = -1;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (c == '\'' && (i == 0 || sql.charAt(i - 1) != '\\')) {
                inSingleQuote = !inSingleQuote;
                continue;
            }
            if (c == ';' && !inSingleQuote) {
                if (semicolonIndex != -1) {
                    return true;
                }
                semicolonIndex = i;
            }
        }

        if (semicolonIndex == -1) {
            return false;
        }

        for (int i = semicolonIndex + 1; i < sql.length(); i++) {
            if (!Character.isWhitespace(sql.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Strips single-line (--) and multi-line (/* ... ​*​/) comments.
     * Simple implementation — does not handle comments inside string literals.
     */
    private String stripComments(String sql) {
        // Remove multi-line comments: /* ... */
        String noBlock = sql.replaceAll("/\\*[\\s\\S]*?\\*/", " ");
        // Remove single-line comments: -- to end of line
        return noBlock.replaceAll("--[^\r\n]*", " ");
    }

    // -------------------------------------------------------------------------
    // Result record
    // -------------------------------------------------------------------------

    public record Classification(
            StatementType statementType,
            boolean isDml,
            boolean isDdl,
            boolean isProcedural,
            boolean hasMultipleStatements,
            boolean hasWhereClause
    ) {
        // Constructor without hasWhereClause for UNKNOWN early return
        Classification(StatementType t, boolean dml, boolean ddl, boolean proc, boolean multi) {
            this(t, dml, ddl, proc, multi, false);
        }

        public boolean isReadOnly() {
            return statementType == StatementType.SELECT;
        }

        public boolean isCritical() {
            return isDml || isDdl || isProcedural || hasMultipleStatements
                    || statementType == StatementType.UNKNOWN;
        }
    }
}
