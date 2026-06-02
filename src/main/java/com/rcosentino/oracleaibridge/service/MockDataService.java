package com.rcosentino.oracleaibridge.service;

import com.rcosentino.oracleaibridge.config.DataProperties;
import com.rcosentino.oracleaibridge.model.QueryResult;
import com.rcosentino.oracleaibridge.security.SensitiveColumnDetector;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Anonymizes a QueryResult produced in DATI_MOCK mode.
 *
 * Strategy per column type:
 *  - Sensitive PII columns  → replaced with plausible but entirely fictitious values.
 *  - Amount columns         → optionally rounded (maskAmounts=true).
 *  - Date columns           → optionally shifted by N days (shiftDates=true).
 *  - Technical identifiers  → kept real (keepTechnicalColumns=true).
 *
 * All configuration comes from oracle-ai-bridge.data.mock.* in application.yml.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MockDataService {

    private final DataProperties dataProperties;
    private final SensitiveColumnDetector sensitiveDetector;

    // -------------------------------------------------------------------------
    // Mock value pools — plausible but entirely fictitious
    // -------------------------------------------------------------------------

    private static final List<String> MOCK_CF = List.of(
            "RSSMRA80A01H501T", "BNCMRA75T45H501A", "VRDGPP65D14F205Y",
            "FLCFNC88P55Z611W", "TRNLGI70C23G224K", "PTRZNI55A41G273E",
            "GLLNTN85L65G273D", "MRNNNA90E45H501X", "CSTLRD78M20D969S",
            "FRRFNC82A22H501N"
    );

    private static final List<String> MOCK_NAMES = List.of(
            "MARIO ROSSI", "ANNA BIANCHI", "LUIGI VERDI", "SOFIA FERRARI",
            "GIACOMO ESPOSITO", "LAURA CONTI", "ROBERTO RICCI", "ELENA GRECO",
            "ANTONIO LOMBARDI", "FRANCESCA MARINO"
    );

    private static final List<String> MOCK_ADDRESSES = List.of(
            "VIA ROMA 1, 00100 ROMA RM",
            "CORSO ITALIA 22, 20121 MILANO MI",
            "VIA GARIBALDI 5, 10100 TORINO TO",
            "VIA NAPOLI 14, 80100 NAPOLI NA",
            "PIAZZA UNITÀ 3, 40100 BOLOGNA BO",
            "VIA FIRENZE 7, 50100 FIRENZE FI"
    );

    private static final List<String> MOCK_EMAILS = List.of(
            "mock.utente1@example.it", "mock.utente2@example.it",
            "mock.utente3@example.it", "mock.utente4@example.it",
            "mock.utente5@example.it", "mock.utente6@example.it"
    );

    private static final List<String> MOCK_PHONES = List.of(
            "0600000001", "0600000002", "0600000003",
            "0600000004", "0600000005", "0600000006"
    );

    /**
     * Maps UPPERCASE column name (or prefix) → mock pool.
     * Used for exact-match sensitive columns.
     */
    private static final Map<String, List<String>> MOCK_BY_COLUMN = Map.of(
            "COD_FIS",      MOCK_CF,
            "COD_FIS_COOB", MOCK_CF,
            "NOMINATIVO",   MOCK_NAMES,
            "INDIRIZZO",    MOCK_ADDRESSES,
            "EMAIL",        MOCK_EMAILS,
            "TELEFONO",     MOCK_PHONES
    );

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Returns a new QueryResult with:
     *  - Sensitive column values replaced by mock data.
     *  - Amount column values rounded (if configured).
     *  - Date-like values shifted (if configured).
     *  - Technical columns kept real.
     */
    public QueryResult anonymize(QueryResult result) {
        if (result == null || result.rows() == null || result.rows().isEmpty()) {
            return result;
        }

        DataProperties.MockProperties cfg = dataProperties.getMock();

        // Classify columns
        Set<String> sensitiveInResult = sensitiveDetector
                .detectInColumns(result.columns())
                .stream()
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Set<String> amountInResult = cfg.isMaskAmounts()
                ? detectAmountColumns(result.columns(), cfg)
                : Set.of();

        log.debug("MOCK anonymization — sensitive={} amounts={} shiftDates={} shiftDays={}",
                sensitiveInResult, amountInResult, cfg.isShiftDates(), cfg.getShiftDatesDays());

        List<Map<String, Object>> anonymized = new ArrayList<>(result.rows().size());
        for (int rowIdx = 0; rowIdx < result.rows().size(); rowIdx++) {
            anonymized.add(anonymizeRow(
                    result.rows().get(rowIdx),
                    result.columns(),
                    sensitiveInResult,
                    amountInResult,
                    cfg,
                    rowIdx));
        }

        return QueryResult.builder()
                .columns(result.columns())
                .rows(List.copyOf(anonymized))
                .rowCount(result.rowCount())
                .truncated(result.truncated())
                .dataMode(result.dataMode())
                .executedSql(result.executedSql())
                .executionMillis(result.executionMillis())
                .build();
    }

    // -------------------------------------------------------------------------
    // Private — row anonymization
    // -------------------------------------------------------------------------

    private Map<String, Object> anonymizeRow(
            Map<String, Object> original,
            List<String> columns,
            Set<String> sensitiveColumns,
            Set<String> amountColumns,
            DataProperties.MockProperties cfg,
            int rowIndex) {

        Map<String, Object> masked = new LinkedHashMap<>(original);

        for (String col : columns) {
            String colUpper = col.toUpperCase();
            Object value = original.get(col);

            if (sensitiveColumns.contains(colUpper)) {
                // Replace with mock PII
                masked.put(col, mockForColumn(colUpper, rowIndex));

            } else if (amountColumns.contains(colUpper) && value instanceof Number n) {
                // Round amounts
                masked.put(col, roundAmount(n));

            } else if (cfg.isShiftDates() && value instanceof String s) {
                // Try to shift date strings
                masked.put(col, tryShiftDate(s, cfg.getShiftDatesDays()));
            }
            // else: keep value as-is (technical columns, non-sensitive strings, etc.)
        }
        return Collections.unmodifiableMap(masked);
    }

    // -------------------------------------------------------------------------
    // Private — mock value generators
    // -------------------------------------------------------------------------

    private Object mockForColumn(String colUpper, int rowIndex) {
        // Exact match in known pool
        if (MOCK_BY_COLUMN.containsKey(colUpper)) {
            List<String> pool = MOCK_BY_COLUMN.get(colUpper);
            return pool.get(rowIndex % pool.size());
        }
        // Pattern-based fallback
        if (colUpper.contains("COD_FIS") || colUpper.endsWith("_CF")) {
            return MOCK_CF.get(rowIndex % MOCK_CF.size());
        }
        if (colUpper.contains("NOMINATIV") || colUpper.contains("NOME")
                || colUpper.contains("COGNOME") || colUpper.endsWith("_NOM")
                || colUpper.endsWith("_COG")) {
            return MOCK_NAMES.get(rowIndex % MOCK_NAMES.size());
        }
        if (colUpper.contains("INDIRIZZ")) {
            return MOCK_ADDRESSES.get(rowIndex % MOCK_ADDRESSES.size());
        }
        if (colUpper.contains("EMAIL") || colUpper.contains("MAIL_ADDR")) {
            return MOCK_EMAILS.get(rowIndex % MOCK_EMAILS.size());
        }
        if (colUpper.contains("TELEFONO") || colUpper.contains("CELLULARE")) {
            return MOCK_PHONES.get(rowIndex % MOCK_PHONES.size());
        }
        return "****";
    }

    private Object roundAmount(Number n) {
        try {
            BigDecimal bd = new BigDecimal(n.toString());
            // Round to nearest 100
            return bd.divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                     .multiply(BigDecimal.valueOf(100));
        } catch (Exception e) {
            return n; // can't round, return original
        }
    }

    private Object tryShiftDate(String s, int days) {
        // Try LocalDate (YYYY-MM-DD)
        try {
            LocalDate d = LocalDate.parse(s);
            return d.plusDays(days).toString();
        } catch (Exception ignored) { /* not a date */ }
        // Try LocalDateTime (YYYY-MM-DDTHH:mm:ss or YYYY-MM-DD HH:mm:ss)
        try {
            LocalDateTime dt = LocalDateTime.parse(s.replace(' ', 'T'));
            return dt.plusDays(days).toString();
        } catch (Exception ignored) { /* not a datetime */ }
        return s; // not a date — keep as-is
    }

    // -------------------------------------------------------------------------
    // Private — column classification
    // -------------------------------------------------------------------------

    private Set<String> detectAmountColumns(
            List<String> columns, DataProperties.MockProperties cfg) {

        return columns.stream()
                .filter(col -> cfg.getAmountColumnPatterns().stream()
                        .anyMatch(pat -> col.toUpperCase().contains(pat.toUpperCase())))
                .map(String::toUpperCase)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
