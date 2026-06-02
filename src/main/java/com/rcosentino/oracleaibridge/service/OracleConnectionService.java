package com.rcosentino.oracleaibridge.service;

import com.rcosentino.oracleaibridge.model.ConnectionTestResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Verifies Oracle connectivity using JDBC metadata only.
 */
@Slf4j
@Service
public class OracleConnectionService {

    /** Injected only if Oracle DataSource bean is present. */
    private final DataSource dataSource;

    @Autowired
    public OracleConnectionService(@Autowired(required = false) DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public ConnectionTestResponse testConnection() {

        if (dataSource == null) {
            log.warn("Connection test requested but DataSource is not configured");
            return ConnectionTestResponse.failure(
                    "DataSource not configured - set ORACLE_URL/ORACLE_USERNAME/ORACLE_PASSWORD " +
                    "or configure active JSON profile (oracle-ai-bridge.db.active-connection)");
        }

        try (Connection connection = dataSource.getConnection()) {
            boolean valid = connection.isValid(5);
            if (!valid) {
                log.warn("Oracle connection obtained from pool but isValid() returned false");
                return ConnectionTestResponse.failure("Connection is not valid (isValid() = false)");
            }

            DatabaseMetaData meta = connection.getMetaData();

            String productName = safeGet(() -> meta.getDatabaseProductName(), "unknown");
            String productVersion = safeGet(() -> meta.getDatabaseProductVersion(), "unknown");
            String dbUsername = safeGet(() -> meta.getUserName(), "unknown");

            log.info("Oracle connection test OK - product={} version={} user={}",
                    productName, productVersion, dbUsername);

            return ConnectionTestResponse.success(productName, productVersion, dbUsername);

        } catch (SQLException e) {
            log.warn("Oracle connection test failed - sqlState={} errorCode={}",
                    e.getSQLState(), e.getErrorCode());
            return ConnectionTestResponse.failure(synthesizeError(e));
        }
    }

    @FunctionalInterface
    private interface MetaSupplier {
        String get() throws SQLException;
    }

    private String safeGet(MetaSupplier supplier, String fallback) {
        try {
            return Optional.ofNullable(supplier.get()).orElse(fallback);
        } catch (SQLException e) {
            log.debug("Could not read metadata field", e);
            return fallback;
        }
    }

    private String synthesizeError(SQLException e) {
        int code = e.getErrorCode();

        return switch (code) {
            case 1017 -> "Authentication failed - check username and password";
            case 12541 -> "No listener - check host and port in ORACLE_URL";
            case 12514 -> "Service name not found - check service name in ORACLE_URL";
            case 12505 -> "SID not found - check SID in ORACLE_URL";
            case 12543 -> "Destination host unreachable - check network or firewall";
            case 17002 -> "Network I/O error - check host reachability and VPN";
            case 28000 -> "Account is locked - contact DBA";
            case 28001 -> "Password expired - contact DBA";
            default -> String.format("Connection failed (Oracle error %d)", code);
        };
    }
}
