package com.rcosentino.oracleaibridge.model;

import lombok.Builder;

/**
 * Metadata for a single Oracle table or view.
 * Populated from ALL_TABLES / ALL_VIEWS — no application data.
 */
@Builder
public record SchemaTableInfo(
        String owner,
        String tableName,
        String tableType,       // TABLE, VIEW, SYNONYM, ...
        String comments,        // from ALL_TAB_COMMENTS
        Long numRows,           // estimated, from ALL_TABLES.NUM_ROWS (may be stale)
        String status           // VALID / INVALID (for views)
) {}
