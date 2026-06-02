package com.rcosentino.oracleaibridge.model;

import lombok.Builder;
import java.util.List;

/**
 * Metadata for a single Oracle index.
 * Populated from ALL_INDEXES + ALL_IND_COLUMNS — no application data.
 */
@Builder
public record SchemaIndexInfo(
        String owner,
        String indexName,
        String tableName,
        String indexType,       // NORMAL, BITMAP, FUNCTION-BASED NORMAL, ...
        boolean unique,
        String status,          // VALID, UNUSABLE
        List<String> columns    // ordered list of indexed column names
) {}
