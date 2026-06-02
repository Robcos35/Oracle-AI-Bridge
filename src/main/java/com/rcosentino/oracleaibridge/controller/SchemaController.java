package com.rcosentino.oracleaibridge.controller;

import com.rcosentino.oracleaibridge.model.*;
import com.rcosentino.oracleaibridge.service.OracleMetadataService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Exposes Oracle schema metadata endpoints.
 *
 * All endpoints are read-only and query only Oracle dictionary views
 * (ALL_TABLES, ALL_TAB_COLUMNS, ALL_INDEXES, ALL_CONSTRAINTS, …).
 * No application data is ever returned.
 */
@RestController
@RequestMapping("/api/schema")
@RequiredArgsConstructor
public class SchemaController {

    private final OracleMetadataService metadataService;

    // =========================================================================
    // Tables
    // =========================================================================

    /**
     * GET /api/schema/tables?keyword=EMISSIONE
     *
     * Returns tables/views whose name contains the keyword.
     * Omit keyword (or leave blank) to get the first 200 accessible objects.
     */
    @GetMapping("/tables")
    public ResponseEntity<?> listTables(
            @RequestParam(required = false) String keyword) {

        if (!metadataService.isAvailable()) {
            return unavailable();
        }
        List<SchemaTableInfo> tables = metadataService.findTables(keyword);
        return ResponseEntity.ok(tables);
    }

    /**
     * GET /api/schema/tables/{tableName}
     *
     * Returns metadata for a single table or view.
     * Returns 404 if not found.
     */
    @GetMapping("/tables/{tableName}")
    public ResponseEntity<?> getTable(@PathVariable String tableName) {
        if (!metadataService.isAvailable()) {
            return unavailable();
        }
        return metadataService.findTable(tableName)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * GET /api/schema/tables/{tableName}/columns
     *
     * Returns all columns of a table, ordered by position.
     */
    @GetMapping("/tables/{tableName}/columns")
    public ResponseEntity<?> getColumns(@PathVariable String tableName) {
        if (!metadataService.isAvailable()) {
            return unavailable();
        }
        List<SchemaColumnInfo> columns = metadataService.findColumns(tableName);
        return ResponseEntity.ok(columns);
    }

    /**
     * GET /api/schema/tables/{tableName}/indexes
     *
     * Returns all indexes on a table with the list of indexed columns.
     */
    @GetMapping("/tables/{tableName}/indexes")
    public ResponseEntity<?> getIndexes(@PathVariable String tableName) {
        if (!metadataService.isAvailable()) {
            return unavailable();
        }
        List<SchemaIndexInfo> indexes = metadataService.findIndexes(tableName);
        return ResponseEntity.ok(indexes);
    }

    /**
     * GET /api/schema/tables/{tableName}/constraints
     *
     * Returns all constraints (PK, UK, FK, CHECK) on a table.
     */
    @GetMapping("/tables/{tableName}/constraints")
    public ResponseEntity<?> getConstraints(@PathVariable String tableName) {
        if (!metadataService.isAvailable()) {
            return unavailable();
        }
        List<SchemaConstraintInfo> constraints = metadataService.findConstraints(tableName);
        return ResponseEntity.ok(constraints);
    }

    // =========================================================================
    // Columns search
    // =========================================================================

    /**
     * GET /api/schema/columns/search?columnName=CODICE_FISCALE
     *
     * Finds all tables/views that have a column matching the given name (LIKE).
     * Useful for the AI to discover which table holds a given field.
     */
    @GetMapping("/columns/search")
    public ResponseEntity<?> searchColumns(
            @RequestParam String columnName) {

        if (!metadataService.isAvailable()) {
            return unavailable();
        }
        if (columnName == null || columnName.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "columnName parameter is required"));
        }
        List<SchemaColumnInfo> columns = metadataService.findColumnsByName(columnName);
        return ResponseEntity.ok(columns);
    }

    // =========================================================================
    // Multi-column table search
    // =========================================================================

    /**
     * GET /api/schema/tables/with-columns?columns=ANNO,EMISSIONE,PRG_EMI
     *
     * Returns tables that contain ALL of the specified columns.
     * Column names are comma-separated, case-insensitive.
     */
    @GetMapping("/tables/with-columns")
    public ResponseEntity<?> findTablesWithColumns(
            @RequestParam String columns) {

        if (!metadataService.isAvailable()) {
            return unavailable();
        }
        if (columns == null || columns.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "columns parameter is required (comma-separated)"));
        }

        List<String> columnList = Arrays.stream(columns.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());

        List<SchemaTableInfo> tables = metadataService.findTablesWithColumns(columnList);
        return ResponseEntity.ok(tables);
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private ResponseEntity<Map<String, String>> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                        "error", "Oracle DataSource not configured",
                        "hint",  "Set ORACLE_URL, ORACLE_USERNAME, ORACLE_PASSWORD environment variables"
                ));
    }
}
