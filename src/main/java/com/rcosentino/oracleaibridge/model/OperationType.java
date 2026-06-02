package com.rcosentino.oracleaibridge.model;

/**
 * Classifies what kind of operation the AI wants to perform.
 *
 * SCHEMA_INSPECTION — read table/column/index/constraint metadata.
 * QUERY_EXECUTION   — run a SELECT query against real or mock data.
 * SQL_ANALYSIS      — static analysis of a SQL string without executing it.
 */
public enum OperationType {
    SCHEMA_INSPECTION,
    QUERY_EXECUTION,
    SQL_ANALYSIS
}
