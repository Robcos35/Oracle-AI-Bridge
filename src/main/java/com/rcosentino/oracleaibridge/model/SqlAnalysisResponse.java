package com.rcosentino.oracleaibridge.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import java.util.List;

/**
 * API response for POST /api/sql/analyze.
 *
 * Maps from SqlAnalysisResult, adding the operationType classification.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SqlAnalysisResponse(
        OperationType operationType,
        String statementType,
        RiskLevel riskLevel,
        boolean containsDml,
        boolean containsDdl,
        boolean containsSensitiveColumns,
        List<String> sensitiveColumns,
        List<String> tables,
        List<String> warnings,
        boolean blocked,
        String summary
) {
    public static SqlAnalysisResponse from(SqlAnalysisResult result) {
        return SqlAnalysisResponse.builder()
                .operationType(OperationType.QUERY_EXECUTION)
                .statementType(result.statementType())
                .riskLevel(result.riskLevel())
                .containsDml(result.containsDml())
                .containsDdl(result.containsDdl())
                .containsSensitiveColumns(result.containsSensitiveColumns())
                .sensitiveColumns(result.sensitiveColumns())
                .tables(result.referencedTables())
                .warnings(result.warnings())
                .blocked(result.blocked())
                .summary(result.summary())
                .build();
    }
}
