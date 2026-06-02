package com.rcosentino.oracleaibridge.controller;

import com.rcosentino.oracleaibridge.approval.ApprovalQueueService;
import com.rcosentino.oracleaibridge.model.DecisionRequest;
import com.rcosentino.oracleaibridge.model.OperationRequest;
import com.rcosentino.oracleaibridge.model.PendingOperation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * REST API for the approval queue.
 *
 * Endpoints:
 *   POST   /api/operations/request         — AI submits a new operation
 *   GET    /api/operations/pending         — list of PENDING operations
 *   GET    /api/operations/{id}            — details of a single operation
 *   POST   /api/operations/{id}/approve    — human approves
 *   POST   /api/operations/{id}/reject     — human rejects
 *   POST   /api/operations/{id}/cancel     — requester or admin cancels
 */
@RestController
@RequestMapping("/api/operations")
@RequiredArgsConstructor
public class ApprovalController {

    private final ApprovalQueueService queueService;

    // =========================================================================
    // Submit
    // =========================================================================

    /**
     * POST /api/operations/request
     *
     * The AI submits a new operation. The SQL (if present) is analysed statically.
     * Returns the created PendingOperation with its assigned id.
     * HTTP 201 Created.
     */
    @PostMapping("/request")
    public ResponseEntity<PendingOperation> request(
            @Valid @RequestBody OperationRequest req) {

        PendingOperation op = queueService.submit(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(op);
    }

    // =========================================================================
    // Query
    // =========================================================================

    /**
     * GET /api/operations/pending
     *
     * Returns all operations currently in PENDING status, newest first.
     */
    @GetMapping("/pending")
    public ResponseEntity<List<PendingOperation>> getPending() {
        return ResponseEntity.ok(queueService.findPending());
    }

    /**
     * GET /api/operations/{id}
     *
     * Returns a single operation by id, regardless of its status.
     * Returns 404 if not found.
     */
    @GetMapping("/{id}")
    public ResponseEntity<PendingOperation> getById(@PathVariable String id) {
        return queueService.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // =========================================================================
    // Decisions
    // =========================================================================

    /**
     * POST /api/operations/{id}/approve
     *
     * Human approves the operation.
     * Body: { "decidedBy": "roberto", "modifiedSql": "(optional override)" }
     *
     * Returns the updated PendingOperation with status=APPROVED.
     */
    @PostMapping("/{id}/approve")
    public ResponseEntity<?> approve(
            @PathVariable String id,
            @Valid @RequestBody DecisionRequest decision) {

        try {
            return ResponseEntity.ok(queueService.approve(id, decision));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * POST /api/operations/{id}/reject
     *
     * Human rejects the operation.
     * Body: { "decidedBy": "roberto", "notes": "Reason for rejection" }
     *
     * Returns the updated PendingOperation with status=REJECTED.
     */
    @PostMapping("/{id}/reject")
    public ResponseEntity<?> reject(
            @PathVariable String id,
            @Valid @RequestBody DecisionRequest decision) {

        try {
            return ResponseEntity.ok(queueService.reject(id, decision));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * POST /api/operations/{id}/cancel
     *
     * Cancels a PENDING operation (no body required).
     * Returns the updated PendingOperation with status=CANCELLED.
     */
    @PostMapping("/{id}/cancel")
    public ResponseEntity<?> cancel(@PathVariable String id) {
        try {
            return ResponseEntity.ok(queueService.cancel(id));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
