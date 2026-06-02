package com.rcosentino.oracleaibridge.controller;

import com.rcosentino.oracleaibridge.model.ConnectionTestResponse;
import com.rcosentino.oracleaibridge.service.OracleConnectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/connection")
@RequiredArgsConstructor
public class ConnectionController {

    private final OracleConnectionService connectionService;

    /**
     * Tests Oracle JDBC connectivity without executing any data query.
     *
     * Returns HTTP 200 in both cases (connected or not).
     * The caller inspects the "connected" boolean to determine outcome.
     */
    @GetMapping("/test")
    public ResponseEntity<ConnectionTestResponse> test() {
        ConnectionTestResponse result = connectionService.testConnection();
        return ResponseEntity.ok(result);
    }
}
