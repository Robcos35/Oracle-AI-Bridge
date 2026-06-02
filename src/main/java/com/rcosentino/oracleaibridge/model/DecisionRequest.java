package com.rcosentino.oracleaibridge.model;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

/**
 * Body for POST /api/operations/{id}/approve and /reject.
 *
 * For approval:  set decidedBy; optionally set modifiedSql to override the AI SQL.
 * For rejection: set decidedBy; optionally set notes to explain why.
 */
@Builder
public record DecisionRequest(

        /** Username of the human making the decision. */
        @NotBlank
        String decidedBy,

        /**
         * Optional SQL override supplied by the reviewer (approve only).
         * If provided and the operation is approved, this SQL replaces the AI-supplied one.
         */
        String modifiedSql,

        /** Optional free-text reason for the decision (useful for rejection). */
        String notes
) {}
