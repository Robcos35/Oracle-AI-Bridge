package com.rcosentino.oracleaibridge.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

/**
 * Response for GET /api/connection/test.
 *
 * On success:  connected=true  + db metadata fields populated.
 * On failure:  connected=false + error message (no password, no stack trace).
 *
 * Null fields are omitted from the JSON output via @JsonInclude.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConnectionTestResponse(
        boolean connected,
        String databaseProductName,
        String databaseProductVersion,
        String username,
        String error
) {

    public static ConnectionTestResponse success(
            String databaseProductName,
            String databaseProductVersion,
            String username) {

        return ConnectionTestResponse.builder()
                .connected(true)
                .databaseProductName(databaseProductName)
                .databaseProductVersion(databaseProductVersion)
                .username(username)
                .build();
    }

    public static ConnectionTestResponse failure(String errorMessage) {
        return ConnectionTestResponse.builder()
                .connected(false)
                .error(errorMessage)
                .build();
    }
}
