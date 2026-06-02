package com.rcosentino.oracleaibridge.controller;

import com.rcosentino.oracleaibridge.model.DataMode;
import com.rcosentino.oracleaibridge.model.SqlAnalysisResponse;
import com.rcosentino.oracleaibridge.model.SqlAnalysisResult;
import com.rcosentino.oracleaibridge.service.SqlRiskAnalyzer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Exposes SQL static analysis without executing the query.
 *
 * POST /api/sql/analyze → returns risk level, statement type, sensitive columns, etc.
 */
@RestController
@RequestMapping("/api/sql")
@RequiredArgsConstructor
public class SqlAnalysisController {

    private final SqlRiskAnalyzer riskAnalyzer;

    /**
     * Analyzes a SQL string statically — no execution occurs.
     *
     * Body:
     * {
     *   "sql":      "SELECT * FROM DBINVLET WHERE ANNO = 2026",
     *   "dataMode": "DATI_REALI"
     * }
     */
    @PostMapping("/analyze")
    public ResponseEntity<SqlAnalysisResponse> analyze(@Valid @RequestBody AnalyzeRequest request) {
        SqlAnalysisResult result = riskAnalyzer.analyze(request.sql(), request.dataMode());
        return ResponseEntity.ok(SqlAnalysisResponse.from(result));
    }

    // -------------------------------------------------------------------------
    // Request body record (inner, avoids creating a model file for a simple DTO)
    // -------------------------------------------------------------------------

    public record AnalyzeRequest(
            @NotBlank String sql,
            @NotNull DataMode dataMode
    ) {}
}
