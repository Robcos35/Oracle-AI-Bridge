package com.rcosentino.oracleaibridge.audit;

/**
 * Classifies the lifecycle events recorded in the audit log.
 */
public enum AuditEventType {
    OPERATION_REQUESTED,
    OPERATION_APPROVED,
    OPERATION_REJECTED,
    OPERATION_CANCELLED,
    OPERATION_EXECUTED,
    OPERATION_FAILED
}
