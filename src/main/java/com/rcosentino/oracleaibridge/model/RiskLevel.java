package com.rcosentino.oracleaibridge.model;

/**
 * Risk classification assigned to an operation by the SQL analyser.
 *
 * LOW      — schema inspection or trivially safe SELECT with no sensitive tables.
 * MEDIUM   — SELECT touching potentially sensitive tables or broad results.
 * HIGH     — SELECT on clearly sensitive data (personal data, financials, credentials).
 * CRITICAL — detected DML/DDL attempt or patterns that should never be executed.
 */
public enum RiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}
