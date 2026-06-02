package com.rcosentino.oracleaibridge.approval;

import com.rcosentino.oracleaibridge.audit.AuditLogService;
import com.rcosentino.oracleaibridge.model.DecisionRequest;
import com.rcosentino.oracleaibridge.model.OperationRequest;
import com.rcosentino.oracleaibridge.model.OperationStatus;
import com.rcosentino.oracleaibridge.model.OperationType;
import com.rcosentino.oracleaibridge.model.PendingOperation;
import com.rcosentino.oracleaibridge.model.RiskLevel;
import com.rcosentino.oracleaibridge.model.SqlAnalysisResult;
import com.rcosentino.oracleaibridge.service.SqlRiskAnalyzer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory approval queue.
 *
 * Stores PendingOperation objects indexed by their UUID.
 * Thread-safe via ConcurrentHashMap; no DB persistence in this phase.
 *
 * Lifecycle: PENDING -> APPROVED | REJECTED | CANCELLED
 *            APPROVED -> EXECUTED | FAILED
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalQueueService {

    private final SqlRiskAnalyzer riskAnalyzer;
    private final AuditLogService auditLogService;

    /** The in-memory store. Key = operation id. */
    private final ConcurrentHashMap<String, PendingOperation> queue = new ConcurrentHashMap<>();

    /**
     * Accepts a new operation request from the AI, runs static SQL analysis,
     * and stores the result as a PENDING operation.
     *
     * @return the created PendingOperation (id is set)
     */
    public PendingOperation submit(OperationRequest request) {
        SqlAnalysisResult analysis = null;
        RiskLevel risk = RiskLevel.LOW;

        if (request.sql() != null && !request.sql().isBlank()) {
            analysis = riskAnalyzer.analyze(request.sql(), request.dataMode());
            risk = analysis.riskLevel();
        } else if (request.operationType() == OperationType.SCHEMA_INSPECTION) {
            risk = RiskLevel.LOW;
        }

        PendingOperation op = PendingOperation.builder()
                .requester(request.requester())
                .operationType(request.operationType())
                .dataMode(request.dataMode())
                .sql(request.sql())
                .description(request.description())
                .riskLevel(risk)
                .analysisResult(analysis)
                .status(OperationStatus.PENDING)
                .build();

        queue.put(op.getId(), op);
        log.info("Operation queued - id={} requester={} type={} risk={}",
                op.getId(), op.getRequester(), op.getOperationType(), op.getRiskLevel());
        auditLogService.logRequested(op);
        return op;
    }

    /** Returns all PENDING operations, newest first. */
    public List<PendingOperation> findPending() {
        return queue.values().stream()
                .filter(op -> op.getStatus() == OperationStatus.PENDING)
                .sorted(Comparator.comparing(PendingOperation::getCreatedAt).reversed())
                .collect(Collectors.toList());
    }

    /** Returns ALL operations (any status), newest first. Useful for history. */
    public List<PendingOperation> findAll() {
        return queue.values().stream()
                .sorted(Comparator.comparing(PendingOperation::getCreatedAt).reversed())
                .collect(Collectors.toList());
    }

    /** Finds a single operation by id. */
    public Optional<PendingOperation> findById(String id) {
        return Optional.ofNullable(queue.get(id));
    }

    /**
     * Approves a PENDING operation.
     * If decision.modifiedSql() is provided, it overrides the AI-supplied SQL.
     */
    public PendingOperation approve(String id, DecisionRequest decision) {
        PendingOperation op = requirePending(id);

        op.setStatus(OperationStatus.APPROVED);
        op.setApprovedAt(Instant.now());
        op.setApprovedBy(decision.decidedBy());
        op.setApprovedSql(
                decision.modifiedSql() != null && !decision.modifiedSql().isBlank()
                        ? decision.modifiedSql()
                        : op.getSql()
        );
        if (decision.notes() != null) {
            op.setResultPreview("Note: " + decision.notes());
        }

        log.info("Operation approved - id={} by={}", id, decision.decidedBy());
        auditLogService.logApproved(op);
        return op;
    }

    /**
     * Rejects a PENDING operation.
     * The rejection reason is stored in errorMessage.
     */
    public PendingOperation reject(String id, DecisionRequest decision) {
        PendingOperation op = requirePending(id);

        op.setStatus(OperationStatus.REJECTED);
        op.setApprovedAt(Instant.now());
        op.setApprovedBy(decision.decidedBy());
        op.setErrorMessage(decision.notes());

        log.info("Operation rejected - id={} by={} reason={}",
                id, decision.decidedBy(), decision.notes());
        auditLogService.logRejected(op);
        return op;
    }

    /**
     * Cancels an operation that is still PENDING or APPROVED (not yet executed).
     * Terminal states (EXECUTED, REJECTED, FAILED, CANCELLED) cannot be cancelled.
     */
    public PendingOperation cancel(String id) {
        PendingOperation op = requireExists(id);
        if (op.isTerminal()) {
            throw new IllegalStateException(
                    "Cannot cancel: operation " + id + " is already in terminal state " + op.getStatus());
        }
        op.setStatus(OperationStatus.CANCELLED);
        log.info("Operation cancelled - id={}", id);
        auditLogService.logCancelled(op);
        return op;
    }

    private PendingOperation requireExists(String id) {
        PendingOperation op = queue.get(id);
        if (op == null) {
            throw new NoSuchElementException("Operation not found: " + id);
        }
        return op;
    }

    private PendingOperation requirePending(String id) {
        PendingOperation op = requireExists(id);
        if (!op.isPending()) {
            throw new IllegalStateException(
                    "Operation " + id + " is not in PENDING state (current: " + op.getStatus() + ")");
        }
        return op;
    }
}
