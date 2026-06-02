package com.rcosentino.oracleaibridge.model;

/**
 * Controls what data the AI is allowed to access.
 *
 * SCHEMA_ONLY  — only metadata (tables, columns, indexes, constraints). No data returned.
 * DATI_MOCK    — synthetic data coherent with schema structure. Requires human approval.
 * DATI_REALI   — real application data. Requires explicit human approval.
 */
public enum DataMode {
    SCHEMA_ONLY,
    DATI_MOCK,
    DATI_REALI
}
