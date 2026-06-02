package com.rcosentino.oracleaibridge.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import java.util.List;
import java.util.Map;

/**
 * Holds the result of a query execution (or mock generation).
 *
 * Rows are represented as a list of maps (columnName → value)
 * to avoid coupling the response to any specific entity structure.
 *
 * Null fields are omitted from JSON output.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record QueryResult(

        /** Column names in the order returned by the query. */
        List<String> columns,

        /** Result rows. Each map entry is columnName → value (may be null). */
        List<Map<String, Object>> rows,

        /** Total rows returned (may be less than actual result if truncated). */
        int rowCount,

        /** True if results were cut at maxRows limit. */
        boolean truncated,

        /**
         * Data mode under which this result was produced.
         * DATI_MOCK rows are synthetic; DATI_REALI rows are real.
         */
        DataMode dataMode,

        /** SQL that was actually executed (may differ from request if modified at approval). */
        String executedSql,

        /** Execution time in milliseconds. */
        Long executionMillis,

        /** Error message if the query failed (rows will be null). */
        String error
) {
    public static QueryResult error(String message) {
        return QueryResult.builder().error(message).rowCount(0).build();
    }
}
