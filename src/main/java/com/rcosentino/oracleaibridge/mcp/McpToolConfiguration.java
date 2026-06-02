package com.rcosentino.oracleaibridge.mcp;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the bridge tool methods as Spring AI tool callbacks,
 * so MCP server auto-configuration can expose them.
 */
@Configuration
public class McpToolConfiguration {

    @Bean
    ToolCallbackProvider oracleBridgeToolCallbackProvider(
            SchemaMcpTools schemaMcpTools,
            OperationMcpTools operationMcpTools) {

        return MethodToolCallbackProvider.builder()
                .toolObjects(schemaMcpTools, operationMcpTools)
                .build();
    }
}
