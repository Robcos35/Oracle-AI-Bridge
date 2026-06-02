package com.rcosentino.oracleaibridge.model;

/**
 * Lifecycle of a PendingOperation.
 *
 * PENDING   — created by the AI, waiting for human review.
 * APPROVED  — human approved; ready for execution.
 * REJECTED  — human rejected; will not be executed.
 * EXECUTED  — successfully executed after approval.
 * FAILED    — execution attempted but threw an error.
 * CANCELLED — withdrawn before a decision was made.
 */
public enum OperationStatus {
    PENDING,
    APPROVED,
    REJECTED,
    EXECUTED,
    FAILED,
    CANCELLED
}
