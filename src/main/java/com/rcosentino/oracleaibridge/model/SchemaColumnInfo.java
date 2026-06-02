package com.rcosentino.oracleaibridge.model;

import lombok.Builder;

/**
 * Metadata for a single column within an Oracle table or view.
 * Populated from ALL_TAB_COLUMNS — no application data.
 */
@Builder
public record SchemaColumnInfo(
        String owner,
        String tableName,
        String columnName,
        Integer columnId,       // position in the table
        String dataType,        // VARCHAR2, NUMBER, DATE, TIMESTAMP, ...
        Integer dataLength,
        Integer dataPrecision,
        Integer dataScale,
        boolean nullable,
        String defaultValue,    // column default expression (if any)
        String comments         // from ALL_COL_COMMENTS
) {}
