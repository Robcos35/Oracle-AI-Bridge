package com.rcosentino.oracleaibridge.controller;

import com.rcosentino.oracleaibridge.model.QueryResult;
import com.rcosentino.oracleaibridge.service.QueryExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.NoSuchElementException;

/**
 * REST endpoint for executing approved operations.
 *
 * POST /api/operations/{id}/execute
 *   — Executes an APPROVED operation.
 *   — Returns QueryResult (rows, columns, metadata).
 *   — Enforces all safety rules (read-only, timeout, row limit, DATI_MOCK anonymization).
 */
@RestController
@RequestMapping("/api/operations")
@RequiredArgsConstructor
public class ExecutionController {

    private final QueryExecutionService executionService;

    /**
     * Executes an approved operation.
     *
     * HTTP 200 — execution completed (check QueryResult.error for runtime errors).
     * HTTP 400 — operation not in APPROVED state.
     * HTTP 404 — operation not found.
     */
    @PostMapping("/{id}/execute")
    public ResponseEntity<?> execute(@PathVariable String id) {
        try {
            QueryResult result = executionService.execute(id);
            return ResponseEntity.ok(result);
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        }
    }
}
