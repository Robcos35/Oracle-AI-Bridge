package com.rcosentino.oracleaibridge.mcp;

import com.rcosentino.oracleaibridge.model.SchemaColumnInfo;
import com.rcosentino.oracleaibridge.model.SchemaConstraintInfo;
import com.rcosentino.oracleaibridge.model.SchemaIndexInfo;
import com.rcosentino.oracleaibridge.model.SchemaTableInfo;
import com.rcosentino.oracleaibridge.service.OracleMetadataService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * MCP tools restricted to schema metadata discovery (schema_only scope).
 *
 * These tools only query Oracle dictionary views via OracleMetadataService.
 * No application data is read and no free-form SQL is executed.
 */
@Component
@RequiredArgsConstructor
public class SchemaMcpTools {

    private final OracleMetadataService metadataService;

    @Tool(name = "search_tables", description = "Search tables and views by keyword in name")
    public List<SchemaTableInfo> searchTables(
            @ToolParam(description = "Keyword to match table/view names", required = false) String keyword) {
        return metadataService.findTables(keyword);
    }

    @Tool(name = "describe_table", description = "Describe a table/view with columns, indexes, and constraints")
    public DescribeTableResponse describeTable(
            @ToolParam(description = "Table or view name", required = true) String tableName) {

        String normalized = normalizeRequiredName(tableName, "tableName");
        Optional<SchemaTableInfo> table = metadataService.findTable(normalized);

        if (table.isEmpty()) {
            return new DescribeTableResponse(
                    false,
                    normalized,
                    null,
                    List.of(),
                    List.of(),
                    List.of(),
                    "Table/view not found or not accessible");
        }

        return new DescribeTableResponse(
                true,
                normalized,
                table.get(),
                metadataService.findColumns(normalized),
                metadataService.findIndexes(normalized),
                metadataService.findConstraints(normalized),
                "ok");
    }

    @Tool(name = "get_table_columns", description = "Get all columns for a table/view")
    public List<SchemaColumnInfo> getTableColumns(
            @ToolParam(description = "Table or view name", required = true) String tableName) {
        return metadataService.findColumns(normalizeRequiredName(tableName, "tableName"));
    }

    @Tool(name = "get_table_indexes", description = "Get all indexes for a table")
    public List<SchemaIndexInfo> getTableIndexes(
            @ToolParam(description = "Table name", required = true) String tableName) {
        return metadataService.findIndexes(normalizeRequiredName(tableName, "tableName"));
    }

    @Tool(name = "get_table_constraints", description = "Get all constraints for a table")
    public List<SchemaConstraintInfo> getTableConstraints(
            @ToolParam(description = "Table name", required = true) String tableName) {
        return metadataService.findConstraints(normalizeRequiredName(tableName, "tableName"));
    }

    @Tool(name = "find_column", description = "Find columns by partial name across accessible tables")
    public List<SchemaColumnInfo> findColumn(
            @ToolParam(description = "Column name or partial name", required = true) String columnName) {
        String normalized = normalizeRequiredName(columnName, "columnName");
        return metadataService.findColumnsByName(normalized);
    }

    @Tool(name = "find_tables_with_columns", description = "Find tables that contain all specified columns")
    public List<SchemaTableInfo> findTablesWithColumns(
            @ToolParam(description = "List of column names that must all exist in the table", required = true)
            List<String> columns) {

        List<String> normalized = normalizeColumns(columns);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("columns must contain at least one non-empty value");
        }
        return metadataService.findTablesWithColumns(normalized);
    }

    private String normalizeRequiredName(String value, String paramName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(paramName + " is required");
        }
        return value.trim().toUpperCase();
    }

    private List<String> normalizeColumns(List<String> columns) {
        if (columns == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String column : columns) {
            if (column != null && !column.isBlank()) {
                String normalized = column.trim().toUpperCase();
                if (!out.contains(normalized)) {
                    out.add(normalized);
                }
            }
        }
        return List.copyOf(out);
    }

    public record DescribeTableResponse(
            boolean found,
            String tableName,
            SchemaTableInfo table,
            List<SchemaColumnInfo> columns,
            List<SchemaIndexInfo> indexes,
            List<SchemaConstraintInfo> constraints,
            String message
    ) {}
}
