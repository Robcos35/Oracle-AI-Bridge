package com.rcosentino.oracleaibridge.security;

import com.rcosentino.oracleaibridge.config.DataProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Detects references to sensitive columns inside a SQL string or a column list.
 *
 * Two detection strategies:
 *  1. Exact match  — column name is in the oracle-ai-bridge.data.sensitive-columns list.
 *  2. Pattern match — column name matches well-known sensitive name patterns
 *     (e.g. endings: _CF, _COD_FIS, _NOM, _COG, _NOME, _COGNOME, _INDIR).
 *
 * Matching is always case-insensitive.
 * No SQL is ever executed.
 */
@Component
@RequiredArgsConstructor
public class SensitiveColumnDetector {

    private final DataProperties dataProperties;

    /**
     * Patterns that, when matched against a column name, flag it as sensitive
     * regardless of whether it appears in the explicit list.
     *
     * Uses word-boundary anchoring where possible to reduce false positives.
     */
    private static final List<Pattern> SENSITIVE_PATTERNS = List.of(
            // Fiscal codes
            Pattern.compile(".*COD_?FIS.*",      Pattern.CASE_INSENSITIVE),
            Pattern.compile(".*_CF$",            Pattern.CASE_INSENSITIVE),
            // Names / surnames
            Pattern.compile(".*(NOMINATIV|COGNOME|\\bNOME\\b).*", Pattern.CASE_INSENSITIVE),
            Pattern.compile(".*_NOM$",           Pattern.CASE_INSENSITIVE),
            Pattern.compile(".*_COG$",           Pattern.CASE_INSENSITIVE),
            // Addresses
            Pattern.compile(".*(INDIRIZZ|CIVICO|CAP|COMUNE_RES).*", Pattern.CASE_INSENSITIVE),
            // Contact details
            Pattern.compile(".*(EMAIL|MAIL_ADDR|TELEFONO|CELLULARE|FAX).*", Pattern.CASE_INSENSITIVE),
            // Generic PII
            Pattern.compile(".*(CODICE_PERS|DATA_NASC|LUOGO_NASC).*", Pattern.CASE_INSENSITIVE)
    );

    // -------------------------------------------------------------------------
    // SQL-level detection (used by SqlRiskAnalyzer)
    // -------------------------------------------------------------------------

    /**
     * Returns the sensitive column names referenced in the given SQL text.
     * Uses word-boundary regex to avoid false positives inside longer tokens.
     */
    public List<String> detect(String sql) {
        if (sql == null || sql.isBlank()) return List.of();

        List<String> found = new ArrayList<>();
        for (String sensitiveColumn : dataProperties.getSensitiveColumns()) {
            Pattern p = Pattern.compile(
                    "\\b" + Pattern.quote(sensitiveColumn) + "\\b",
                    Pattern.CASE_INSENSITIVE);
            if (p.matcher(sql).find()) {
                found.add(sensitiveColumn.toUpperCase());
            }
        }
        return List.copyOf(found);
    }

    public boolean hasSensitiveColumns(String sql) {
        return !detect(sql).isEmpty();
    }

    // -------------------------------------------------------------------------
    // Column-list-level detection (used by MockDataService on result columns)
    // -------------------------------------------------------------------------

    /**
     * Given a list of result column names, returns those that are sensitive
     * (either by exact list match or by pattern match).
     */
    public List<String> detectInColumns(List<String> columnNames) {
        if (columnNames == null) return List.of();
        List<String> found = new ArrayList<>();
        for (String col : columnNames) {
            if (isSensitive(col) && !found.contains(col.toUpperCase())) {
                found.add(col.toUpperCase());
            }
        }
        return List.copyOf(found);
    }

    /**
     * Returns true if a single column name is considered sensitive,
     * via exact list match or pattern match.
     */
    public boolean isSensitive(String columnName) {
        if (columnName == null) return false;
        // 1. Exact match against the configured list
        boolean exactMatch = dataProperties.getSensitiveColumns().stream()
                .anyMatch(s -> s.equalsIgnoreCase(columnName));
        if (exactMatch) return true;
        // 2. Pattern match
        return SENSITIVE_PATTERNS.stream()
                .anyMatch(p -> p.matcher(columnName).matches());
    }
}
