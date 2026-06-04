package com.rcosentino.oracleaibridge.service;

import com.rcosentino.oracleaibridge.config.OracleProperties;
import com.rcosentino.oracleaibridge.model.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Reads Oracle schema metadata from ALL_* dictionary views.
 *
 * Rules enforced:
 *  - Only ALL_TABLES, ALL_TAB_COLUMNS, ALL_INDEXES, ALL_IND_COLUMNS,
 *    ALL_CONSTRAINTS, ALL_CONS_COLUMNS, ALL_VIEWS, ALL_TAB_COMMENTS,
 *    ALL_COL_COMMENTS are queried.
 *  - No application data is read.
 *  - All user input is passed as bind parameters (no string concatenation).
 *  - Table names are normalised to UPPERCASE (Oracle standard).
 */
@Slf4j
@Service
public class OracleMetadataService {

    private final JdbcTemplate jdbc;
    private final boolean available;

    @Autowired
    public OracleMetadataService(
            @Autowired(required = false) DataSource dataSource,
            OracleProperties oracleProperties) {
        if (dataSource != null) {
            this.jdbc = new JdbcTemplate(dataSource);
            // Apply the same query timeout used by QueryExecutionService so that
            // metadata calls (ALL_TAB_COLUMNS, ALL_TABLES, etc.) don't block the
            // MCP handler thread longer than the client's own MCP timeout.
            this.jdbc.setQueryTimeout(oracleProperties.getQueryTimeoutSeconds());
            this.available = true;
        } else {
            this.jdbc = null;
            this.available = false;
        }
    }

    /** True if a DataSource is configured and the service can operate. */
    public boolean isAvailable() {
        return available;
    }

    // =========================================================================
    // Tables
    // =========================================================================

    /**
     * Returns tables whose name matches the given keyword (case-insensitive LIKE).
     * Pass null or blank to get the first 200 accessible tables.
     */
    public List<SchemaTableInfo> findTables(String keyword) {
        requireAvailable();

        String filter = (keyword == null || keyword.isBlank())
                ? "%" : "%" + keyword.toUpperCase() + "%";

        String sql = """
                SELECT t.owner,
                       t.table_name,
                       'TABLE'       AS table_type,
                       c.comments,
                       t.num_rows,
                       t.status
                FROM   ALL_TABLES t
                LEFT JOIN ALL_TAB_COMMENTS c
                       ON c.owner = t.owner AND c.table_name = t.table_name
                WHERE  t.owner = USER
                  AND  t.table_name LIKE ?
                UNION ALL
                SELECT v.owner,
                       v.view_name,
                       'VIEW'        AS table_type,
                       c.comments,
                       NULL          AS num_rows,
                       'VALID'       AS status
                FROM   ALL_VIEWS v
                LEFT JOIN ALL_TAB_COMMENTS c
                       ON c.owner = v.owner AND c.table_name = v.view_name
                WHERE  v.owner = USER
                  AND  v.view_name LIKE ?
                ORDER BY 1, 2
                FETCH FIRST 200 ROWS ONLY
                """;

        log.debug("findTables keyword={}", keyword);
        return jdbc.query(sql, ps -> {
            ps.setString(1, filter);
            ps.setString(2, filter);
        }, (rs, rowNum) -> SchemaTableInfo.builder()
                .owner(rs.getString("owner"))
                .tableName(rs.getString("table_name"))
                .tableType(rs.getString("table_type"))
                .comments(rs.getString("comments"))
                .numRows(rs.getLong("num_rows") == 0 && rs.wasNull() ? null : rs.getLong("num_rows"))
                .status(rs.getString("status"))
                .build());
    }

    /**
     * Returns metadata for a single table or view (exact name match).
     */
    public Optional<SchemaTableInfo> findTable(String tableName) {
        requireAvailable();
        String name = tableName.toUpperCase();

        String sql = """
                SELECT t.owner,
                       t.table_name,
                       'TABLE'   AS table_type,
                       c.comments,
                       t.num_rows,
                       t.status
                FROM   ALL_TABLES t
                LEFT JOIN ALL_TAB_COMMENTS c
                       ON c.owner = t.owner AND c.table_name = t.table_name
                WHERE  t.owner = USER
                  AND  t.table_name = ?
                UNION ALL
                SELECT v.owner,
                       v.view_name,
                       'VIEW'    AS table_type,
                       c.comments,
                       NULL,
                       'VALID'
                FROM   ALL_VIEWS v
                LEFT JOIN ALL_TAB_COMMENTS c
                       ON c.owner = v.owner AND c.table_name = v.view_name
                WHERE  v.owner = USER
                  AND  v.view_name = ?
                FETCH FIRST 1 ROWS ONLY
                """;

        log.debug("findTable name={}", name);
        List<SchemaTableInfo> result = jdbc.query(sql, ps -> {
            ps.setString(1, name);
            ps.setString(2, name);
        }, (rs, rowNum) -> SchemaTableInfo.builder()
                .owner(rs.getString("owner"))
                .tableName(rs.getString("table_name"))
                .tableType(rs.getString("table_type"))
                .comments(rs.getString("comments"))
                .numRows(rs.getLong("num_rows") == 0 && rs.wasNull() ? null : rs.getLong("num_rows"))
                .status(rs.getString("status"))
                .build());

        return result.stream().findFirst();
    }

    // =========================================================================
    // Columns
    // =========================================================================

    /**
     * Returns all columns for a given table, ordered by column position.
     */
    public List<SchemaColumnInfo> findColumns(String tableName) {
        requireAvailable();
        String name = tableName.toUpperCase();

        String sql = """
                SELECT c.owner,
                       c.table_name,
                       c.column_name,
                       c.column_id,
                       c.data_type,
                       c.data_length,
                       c.data_precision,
                       c.data_scale,
                       c.nullable,
                       c.data_default,
                       cc.comments
                FROM   ALL_TAB_COLUMNS c
                LEFT JOIN ALL_COL_COMMENTS cc
                       ON cc.owner       = c.owner
                      AND cc.table_name  = c.table_name
                      AND cc.column_name = c.column_name
                WHERE  c.owner      = USER
                  AND  c.table_name = ?
                ORDER BY c.column_id
                """;

        log.debug("findColumns tableName={}", name);
        return jdbc.query(sql, ps -> ps.setString(1, name),
                (rs, rowNum) -> SchemaColumnInfo.builder()
                        .owner(rs.getString("owner"))
                        .tableName(rs.getString("table_name"))
                        .columnName(rs.getString("column_name"))
                        .columnId(rs.getInt("column_id"))
                        .dataType(rs.getString("data_type"))
                        .dataLength(rs.getInt("data_length"))
                        .dataPrecision(nullableInt(rs, "data_precision"))
                        .dataScale(nullableInt(rs, "data_scale"))
                        .nullable("Y".equalsIgnoreCase(rs.getString("nullable")))
                        .defaultValue(rs.getString("data_default"))
                        .comments(rs.getString("comments"))
                        .build());
    }

    /**
     * Searches for columns by name (LIKE, case-insensitive) across all accessible tables.
     * Returns at most 200 results.
     */
    public List<SchemaColumnInfo> findColumnsByName(String columnName) {
        requireAvailable();
        String filter = "%" + columnName.toUpperCase() + "%";

        String sql = """
                SELECT c.owner,
                       c.table_name,
                       c.column_name,
                       c.column_id,
                       c.data_type,
                       c.data_length,
                       c.data_precision,
                       c.data_scale,
                       c.nullable,
                       c.data_default,
                       cc.comments
                FROM   ALL_TAB_COLUMNS c
                LEFT JOIN ALL_COL_COMMENTS cc
                       ON cc.owner       = c.owner
                      AND cc.table_name  = c.table_name
                      AND cc.column_name = c.column_name
                WHERE  c.owner       = USER
                  AND  c.column_name LIKE ?
                ORDER BY c.owner, c.table_name, c.column_id
                FETCH FIRST 200 ROWS ONLY
                """;

        log.debug("findColumnsByName columnName={}", columnName);
        return jdbc.query(sql, ps -> ps.setString(1, filter),
                (rs, rowNum) -> SchemaColumnInfo.builder()
                        .owner(rs.getString("owner"))
                        .tableName(rs.getString("table_name"))
                        .columnName(rs.getString("column_name"))
                        .columnId(rs.getInt("column_id"))
                        .dataType(rs.getString("data_type"))
                        .dataLength(rs.getInt("data_length"))
                        .dataPrecision(nullableInt(rs, "data_precision"))
                        .dataScale(nullableInt(rs, "data_scale"))
                        .nullable("Y".equalsIgnoreCase(rs.getString("nullable")))
                        .defaultValue(rs.getString("data_default"))
                        .comments(rs.getString("comments"))
                        .build());
    }

    /**
     * Finds tables that contain ALL of the specified column names.
     * Useful for the AI to locate which table holds a given set of fields.
     */
    public List<SchemaTableInfo> findTablesWithColumns(List<String> columnNames) {
        requireAvailable();

        if (columnNames == null || columnNames.isEmpty()) {
            return Collections.emptyList();
        }

        // Normalise to UPPERCASE
        List<String> upperNames = columnNames.stream()
                .map(String::toUpperCase)
                .distinct()
                .collect(Collectors.toList());

        // Build IN-clause placeholders: (?,?,?)
        String placeholders = upperNames.stream()
                .map(n -> "?")
                .collect(Collectors.joining(","));

        String sql = String.format("""
                SELECT t.owner,
                       t.table_name,
                       'TABLE'   AS table_type,
                       c.comments,
                       t.num_rows,
                       t.status
                FROM   ALL_TABLES t
                LEFT JOIN ALL_TAB_COMMENTS c
                       ON c.owner = t.owner AND c.table_name = t.table_name
                WHERE  t.owner = USER
                  AND  (t.owner, t.table_name) IN (
                           SELECT owner, table_name
                           FROM   ALL_TAB_COLUMNS
                           WHERE  owner = USER
                             AND  column_name IN (%s)
                           GROUP BY owner, table_name
                           HAVING COUNT(DISTINCT column_name) = %d
                       )
                ORDER BY t.owner, t.table_name
                FETCH FIRST 100 ROWS ONLY
                """, placeholders, upperNames.size());

        log.debug("findTablesWithColumns columns={}", upperNames);
        return jdbc.query(sql, ps -> {
            for (int i = 0; i < upperNames.size(); i++) {
                ps.setString(i + 1, upperNames.get(i));
            }
        }, (rs, rowNum) -> SchemaTableInfo.builder()
                .owner(rs.getString("owner"))
                .tableName(rs.getString("table_name"))
                .tableType(rs.getString("table_type"))
                .comments(rs.getString("comments"))
                .numRows(rs.getLong("num_rows") == 0 && rs.wasNull() ? null : rs.getLong("num_rows"))
                .status(rs.getString("status"))
                .build());
    }

    // =========================================================================
    // Indexes
    // =========================================================================

    /**
     * Returns all indexes on a given table, with their columns.
     */
    public List<SchemaIndexInfo> findIndexes(String tableName) {
        requireAvailable();
        String name = tableName.toUpperCase();

        // Fetch raw rows (one per index column), then group in Java
        String sql = """
                SELECT i.owner,
                       i.index_name,
                       i.table_name,
                       i.index_type,
                       CASE i.uniqueness WHEN 'UNIQUE' THEN 1 ELSE 0 END AS is_unique,
                       i.status,
                       ic.column_name,
                       ic.column_position
                FROM   ALL_INDEXES i
                JOIN   ALL_IND_COLUMNS ic
                       ON ic.index_owner = i.owner
                      AND ic.index_name  = i.index_name
                WHERE  i.owner      = USER
                  AND  i.table_name = ?
                ORDER BY i.index_name, ic.column_position
                """;

        log.debug("findIndexes tableName={}", name);
        List<Map<String, Object>> rows = jdbc.queryForList(sql, name);
        return groupIndexRows(rows);
    }

    // =========================================================================
    // Constraints
    // =========================================================================

    /**
     * Returns all constraints on a given table, with their columns.
     * Constraint types: P=Primary Key, U=Unique, R=Foreign Key, C=Check.
     */
    public List<SchemaConstraintInfo> findConstraints(String tableName) {
        requireAvailable();
        String name = tableName.toUpperCase();

        String sql = """
                SELECT con.owner,
                       con.constraint_name,
                       con.table_name,
                       con.constraint_type,
                       con.status,
                       con.search_condition,
                       con.r_owner,
                       rt.table_name  AS ref_table,
                       cc.column_name,
                       cc.position
                FROM   ALL_CONSTRAINTS con
                JOIN   ALL_CONS_COLUMNS cc
                       ON cc.owner           = con.owner
                      AND cc.constraint_name = con.constraint_name
                LEFT JOIN ALL_CONSTRAINTS rc
                       ON rc.owner           = con.r_owner
                      AND rc.constraint_name = con.r_constraint_name
                LEFT JOIN ALL_TABLES rt
                       ON rt.owner      = rc.owner
                      AND rt.table_name = rc.table_name
                WHERE  con.owner      = USER
                  AND  con.table_name = ?
                  AND  con.constraint_type IN ('P', 'U', 'R', 'C')
                ORDER BY con.constraint_name, cc.position
                """;

        log.debug("findConstraints tableName={}", name);
        List<Map<String, Object>> rows = jdbc.queryForList(sql, name);
        return groupConstraintRows(rows);
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private void requireAvailable() {
        if (!available) {
            throw new IllegalStateException(
                    "Metadata service unavailable: DataSource not configured. " +
                    "Set ORACLE_URL, ORACLE_USERNAME, ORACLE_PASSWORD.");
        }
    }

    private Integer nullableInt(java.sql.ResultSet rs, String col) throws java.sql.SQLException {
        int val = rs.getInt(col);
        return rs.wasNull() ? null : val;
    }

    /** Groups flat index rows (one per column) into SchemaIndexInfo objects. */
    private List<SchemaIndexInfo> groupIndexRows(List<Map<String, Object>> rows) {
        // Accumulate columns per index key, preserve insertion order
        Map<String, List<String>> columnsByKey = new LinkedHashMap<>();
        Map<String, Map<String, Object>> firstRowByKey = new LinkedHashMap<>();

        for (Map<String, Object> row : rows) {
            String key = str(row, "owner") + "." + str(row, "index_name");
            firstRowByKey.putIfAbsent(key, row);
            columnsByKey.computeIfAbsent(key, k -> new ArrayList<>())
                    .add(str(row, "column_name"));
        }

        return firstRowByKey.entrySet().stream()
                .map(e -> {
                    Map<String, Object> r = e.getValue();
                    return SchemaIndexInfo.builder()
                            .owner(str(r, "owner"))
                            .indexName(str(r, "index_name"))
                            .tableName(str(r, "table_name"))
                            .indexType(str(r, "index_type"))
                            .unique(num(r, "is_unique") == 1)
                            .status(str(r, "status"))
                            .columns(columnsByKey.get(e.getKey()))
                            .build();
                })
                .collect(Collectors.toList());
    }

    /** Groups flat constraint rows (one per column) into SchemaConstraintInfo objects. */
    private List<SchemaConstraintInfo> groupConstraintRows(List<Map<String, Object>> rows) {
        Map<String, List<String>> columnsByKey = new LinkedHashMap<>();
        Map<String, Map<String, Object>> firstRowByKey = new LinkedHashMap<>();

        for (Map<String, Object> row : rows) {
            String key = str(row, "owner") + "." + str(row, "constraint_name");
            firstRowByKey.putIfAbsent(key, row);
            columnsByKey.computeIfAbsent(key, k -> new ArrayList<>())
                    .add(str(row, "column_name"));
        }

        return firstRowByKey.entrySet().stream()
                .map(e -> {
                    Map<String, Object> r = e.getValue();
                    return SchemaConstraintInfo.builder()
                            .owner(str(r, "owner"))
                            .constraintName(str(r, "constraint_name"))
                            .tableName(str(r, "table_name"))
                            .constraintType(str(r, "constraint_type"))
                            .status(str(r, "status"))
                            .searchCondition(str(r, "search_condition"))
                            .refOwner(str(r, "r_owner"))
                            .refTable(str(r, "ref_table"))
                            .columns(columnsByKey.get(e.getKey()))
                            .build();
                })
                .collect(Collectors.toList());
    }

    private String str(Map<String, Object> row, String key) {
        Object v = row.get(key.toUpperCase());
        return v != null ? v.toString() : null;
    }

    private long num(Map<String, Object> row, String key) {
        Object v = row.get(key.toUpperCase());
        if (v == null) return 0;
        if (v instanceof Number n) return n.longValue();
        return Long.parseLong(v.toString());
    }
}
            