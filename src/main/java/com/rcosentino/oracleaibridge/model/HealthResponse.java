package com.rcosentino.oracleaibridge.model;

import lombok.Builder;

@Builder
public record HealthResponse(String status, String app) {
}
