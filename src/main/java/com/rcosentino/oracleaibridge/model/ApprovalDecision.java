package com.rcosentino.oracleaibridge.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

/**
 * Carries the human reviewer's decision for a PendingOperation.
 *
 * Submitted via the approval UI (Phase 5) to the ApprovalService.
 */
@Builder
public record ApprovalDecision(

        /** ID of the PendingOperation being decided. */
        @NotBlank
        String operationId,

        /** True = approve and proceed to execution; false = reject. */
        @NotNull
        Boolean approved,

        /** Username of the human making the decision. */
        @NotBlank
        String decidedBy,

        /**
         * Optional override SQL supplied by the human reviewer.
         * If not null and approved=true, this SQL replaces the AI-supplied one.
         */
        String modifiedSql,

        /** Optional free-text note from the reviewer (stored in the operation). */
        String notes
) {}
