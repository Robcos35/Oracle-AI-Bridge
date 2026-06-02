package com.rcosentino.oracleaibridge.controller;

import com.rcosentino.oracleaibridge.approval.ApprovalQueueService;
import com.rcosentino.oracleaibridge.model.DecisionRequest;
import com.rcosentino.oracleaibridge.service.QueryExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Thymeleaf controller for the minimal approval UI.
 *
 * Pages:
 *   GET  /ui/operations           — list of all operations
 *   GET  /ui/operations/{id}      — operation detail, approve/reject/execute forms
 *   POST /ui/operations/{id}/approve  — approve decision (Phase 7)
 *   POST /ui/operations/{id}/reject   — reject decision (Phase 7)
 *   POST /ui/operations/{id}/execute  — trigger execution (Phase 8)
 */
@Controller
@RequestMapping("/ui/operations")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "oracle-ai-bridge.ui", name = "enabled", havingValue = "true", matchIfMissing = true)
public class UiController {

    private final ApprovalQueueService queueService;
    private final QueryExecutionService executionService;

    // =========================================================================
    // Pages
    // =========================================================================

    @GetMapping
    public String list(Model model) {
        model.addAttribute("operations", queueService.findAll());
        return "operations/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable String id, Model model) {
        return queueService.findById(id)
                .map(op -> {
                    model.addAttribute("op", op);
                    return "operations/detail";
                })
                .orElse("redirect:/ui/operations");
    }

    // =========================================================================
    // Decisions (Phase 7)
    // =========================================================================

    @PostMapping("/{id}/approve")
    public String approve(
            @PathVariable String id,
            @RequestParam String decidedBy,
            @RequestParam(required = false) String modifiedSql,
            @RequestParam(required = false) String notes,
            RedirectAttributes attrs) {

        try {
            queueService.approve(id, DecisionRequest.builder()
                    .decidedBy(decidedBy.trim())
                    .modifiedSql(modifiedSql)
                    .notes(notes)
                    .build());
            attrs.addFlashAttribute("successMessage", "Operation approved by " + decidedBy.trim());
        } catch (Exception e) {
            attrs.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/ui/operations/" + id;
    }

    @PostMapping("/{id}/reject")
    public String reject(
            @PathVariable String id,
            @RequestParam String decidedBy,
            @RequestParam(required = false) String notes,
            RedirectAttributes attrs) {

        try {
            queueService.reject(id, DecisionRequest.builder()
                    .decidedBy(decidedBy.trim())
                    .notes(notes)
                    .build());
            attrs.addFlashAttribute("successMessage", "Operation rejected by " + decidedBy.trim());
        } catch (Exception e) {
            attrs.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/ui/operations/" + id;
    }

    // =========================================================================
    // Execution (Phase 8)
    // =========================================================================

    @PostMapping("/{id}/execute")
    public String execute(@PathVariable String id, RedirectAttributes attrs) {
        try {
            executionService.execute(id);
            attrs.addFlashAttribute("successMessage", "Query executed successfully");
        } catch (Exception e) {
            attrs.addFlashAttribute("errorMessage", "Execution failed: " + e.getMessage());
        }
        return "redirect:/ui/operations/" + id;
    }
}
