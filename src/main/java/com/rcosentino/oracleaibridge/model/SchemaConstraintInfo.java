package com.rcosentino.oracleaibridge.model;

import lombok.Builder;
import java.util.List;

/**
 * Metadata for a single Oracle constraint.
 * Populated from ALL_CONSTRAINTS + ALL_CONS_COLUMNS — no application data.
 */
@Builder
public record SchemaConstraintInfo(
        String owner,
        String constraintName,
        String tableName,
        String constraintType,  // P=Primary, U=Unique, R=Foreign Key, C=Check
        String status,          // ENABLED / DISABLED
        List<String> columns,   // columns covered by the constraint
        String refOwner,        // for FK: referenced schema
        String refTable,        // for FK: referenced table
        String searchCondition  // for CHECK constraints
) {}
