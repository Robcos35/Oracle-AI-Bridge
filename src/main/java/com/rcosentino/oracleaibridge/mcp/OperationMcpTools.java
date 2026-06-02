package com.rcosentino.oracleaibridge.mcp;

import com.rcosentino.oracleaibridge.approval.ApprovalQueueService;
import com.rcosentino.oracleaibridge.model.DataMode;
import com.rcosentino.oracleaibridge.model.OperationRequest;
import com.rcosentino.oracleaibridge.model.OperationStatus;
import com.rcosentino.oracleaibridge.model.OperationType;
import com.rcosentino.oracleaibridge.model.PendingOperation;
import com.rcosentino.oracleaibridge.model.QueryResult;
import com.rcosentino.oracleaibridge.model.SqlAnalysisResult;
import com.rcosentino.oracleaibridge.service.SqlRiskAnalyzer;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * MCP tools for query execution requests.
 *
 * Important: request_query_execution NEVER executes SQL.
 * It only creates a PendingOperation in the approval queue.
 */
@Component
@RequiredArgsConstructor
public class OperationMcpTools {

    private final ApprovalQueueService queueService;
    private final SqlRiskAnalyzer riskAnalyzer;

    @Tool(name = "request_query_execution", description = "Create a pending query operation for human approval")
    public RequestQueryExecutionResponse requestQueryExecution(
            @ToolParam(description = "SQL query to propose", required = true) String sql,
            @ToolParam(description = "Data mode: SCHEMA_ONLY, DATI_MOCK, DATI_REALI", required = true) String dataMode,
            @ToolParam(description = "Requested max rows hint for approver", required = false) Integer maxRows,
            @ToolParam(description = "Why this query is needed", required = false) String description) {

        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("sql is required");
        }

        DataMode mode = parseDataMode(dataMode);
        int requestedMaxRows = normalizeMaxRows(maxRows);
        if (mode == DataMode.SCHEMA_ONLY) {
            throw new IllegalArgumentException("SCHEMA_ONLY cannot be used for query execution requests");
        }

        // Explicitly use static analysis before enqueuing (as required by the project rules).
        SqlAnalysisResult analysis = riskAnalyzer.analyze(sql, mode);

        String safeDescription = (description == null || description.isBlank())
                ? "Requested from MCP tool"
                : description.trim();

        PendingOperation op = queueService.submit(OperationRequest.builder()
                .requester("mcp")
                .operationType(OperationType.QUERY_EXECUTION)
                .dataMode(mode)
                .sql(sql)
                .description(safeDescription + " | requestedMaxRows=" + requestedMaxRows)
                .build());

        String message = analysis.blocked()
                ? "Query submitted as pending with CRITICAL analysis warnings. Human review required."
                : "Query submitted as pending. Await human approval in UI.";

        return new RequestQueryExecutionResponse(
                op.getId(),
                op.getStatus().name(),
                op.getRiskLevel().name(),
                analysis.warnings() != null ? analysis.warnings() : List.of(),
                analysis.blocked(),
                mode.name(),
                requestedMaxRows,
                message);
    }

    @Tool(name = "get_operation_status", description = "Get the current status of a requested operation")
    public OperationStatusResponse getOperationStatus(
            @ToolParam(description = "Operation id", required = true) String operationId) {

        PendingOperation op = queueService.findById(requireId(operationId))
                .orElseThrow(() -> new IllegalArgumentException("Operation not found: " + operationId));

        List<String> warnings = op.getAnalysisResult() != null && op.getAnalysisResult().warnings() != null
                ? op.getAnalysisResult().warnings()
                : List.of();

        return new OperationStatusResponse(
                op.getId(),
                op.getStatus().name(),
                op.getRiskLevel() != null ? op.getRiskLevel().name() : null,
                op.getDataMode() != null ? op.getDataMode().name() : null,
                op.getOperationType() != null ? op.getOperationType().name() : null,
                warnings,
                op.getErrorMessage(),
                buildStatusMessage(op));
    }

    @Tool(name = "get_operation_result", description = "Get result only when operation is EXECUTED")
    public OperationResultResponse getOperationResult(
            @ToolParam(description = "Operation id", required = true) String operationId) {

        PendingOperation op = queueService.findById(requireId(operationId))
                .orElseThrow(() -> new IllegalArgumentException("Operation not found: " + operationId));

        OperationStatus status = op.getStatus();
        if (status == OperationStatus.EXECUTED) {
            return new OperationResultResponse(
                    op.getId(),
                    status.name(),
                    "Operation executed. Returning result.",
                    op.getQueryResult(),
                    null);
        }

        if (status == OperationStatus.FAILED || status == OperationStatus.REJECTED || status == OperationStatus.CANCELLED) {
            return new OperationResultResponse(
                    op.getId(),
                    status.name(),
                    "Operation is in terminal non-executed state.",
                    null,
                    op.getErrorMessage());
        }

        return new OperationResultResponse(
                op.getId(),
                status.name(),
                "Operation is not executed yet. It is still pending approval or execution.",
                null,
                null);
    }

    private String requireId(String operationId) {
        if (operationId == null || operationId.isBlank()) {
            throw new IllegalArgumentException("operationId is required");
        }
        return operationId.trim();
    }

    private DataMode parseDataMode(String dataMode) {
        if (dataMode == null || dataMode.isBlank()) {
            return DataMode.DATI_MOCK;
        }
        String normalized = dataMode.trim().toUpperCase().replace('-', '_');
        return switch (normalized) {
            case "SCHEMA_ONLY" -> DataMode.SCHEMA_ONLY;
            case "DATI_MOCK", "MOCK", "DATA_MOCK" -> DataMode.DATI_MOCK;
            case "DATI_REALI", "REAL", "REAL_DATA" -> DataMode.DATI_REALI;
            default -> throw new IllegalArgumentException("Unsupported dataMode: " + dataMode);
        };
    }

    private int normalizeMaxRows(Integer maxRows) {
        if (maxRows == null) {
            return 100;
        }
        if (maxRows < 1) {
            return 1;
        }
        return Math.min(maxRows, 1000);
    }

    private String buildStatusMessage(PendingOperation op) {
        return switch (op.getStatus()) {
            case PENDING -> "Waiting for human approval";
            case APPROVED -> "Approved. Waiting for execution";
            case EXECUTED -> "Executed successfully";
            case REJECTED -> "Rejected by human reviewer";
            case FAILED -> "Execution failed";
            case CANCELLED -> "Cancelled";
        };
    }

    public record RequestQueryExecutionResponse(
            String operationId,
            String status,
            String riskLevel,
            List<String> warnings,
            boolean blocked,
            String dataMode,
            int requestedMaxRows,
            String message
    ) {}

    public record OperationStatusResponse(
            String operationId,
            String status,
            String riskLevel,
            String dataMode,
            String operationType,
            List<String> warnings,
            String errorMessage,
            String message
    ) {}

    public record OperationResultResponse(
            String operationId,
            String status,
            String message,
            QueryResult result,
            String errorMessage
    ) {}
}
