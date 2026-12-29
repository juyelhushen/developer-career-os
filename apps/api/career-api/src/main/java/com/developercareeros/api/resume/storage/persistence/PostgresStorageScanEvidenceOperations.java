package com.developercareeros.api.resume.storage.persistence;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.UUID;
import javax.sql.DataSource;

public final class PostgresStorageScanEvidenceOperations implements StorageScanEvidenceOperations {
    private final DataSource dataSource;

    public PostgresStorageScanEvidenceOperations(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public StorageScanEvidenceResult record(StorageScanEvidenceCommand command) {
        try {
            return call(connection -> {
                var lease = command.attempt();
                try (var statement = connection.prepareStatement(
                        "select * from storage_private.record_storage_scan_evidence(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")) {
                    statement.setObject(1, lease.operationId());
                    statement.setObject(2, lease.attemptId());
                    statement.setLong(3, lease.generation());
                    statement.setObject(4, lease.leaseToken());
                    statement.setObject(5, command.scanRequestId());
                    statement.setShort(6, lease.providerCode());
                    statement.setObject(7, lease.providerNamespaceId());
                    statement.setString(8, lease.destinationBucket());
                    statement.setString(9, lease.destinationKey());
                    statement.setString(10, command.objectVersionId());
                    statement.setString(11, command.verifiedChecksum());
                    statement.setString(12, command.documentFormat().name());
                    statement.setString(13, command.policyId());
                    statement.setString(14, command.policyVersion());
                    statement.setString(15, command.outcome().name());
                    try (var result = statement.executeQuery()) {
                        if (!result.next()) {
                            throw new SQLException("Scan evidence routine returned no result.");
                        }
                        Timestamp scannedAt = result.getTimestamp(5);
                        return new StorageScanEvidenceResult(
                                result.getObject(1, UUID.class),
                                result.getLong(2),
                                result.getObject(3, UUID.class),
                                StorageScanOutcome.valueOf(result.getString(4)),
                                scannedAt.toInstant());
                    }
                }
            });
        } catch (SQLException failure) {
            if ("P0001".equals(failure.getSQLState()) || "23505".equals(failure.getSQLState())) {
                throw new StorageScanEvidenceConflictException(failure);
            }
            throw new StorageScanEvidenceUnavailableException(
                    "Trusted scan evidence could not be confirmed.", failure);
        }
    }

    private <T> T call(SqlCall<T> operation) throws SQLException {
        try {
            return transaction(operation);
        } catch (SQLException failure) {
            if (!mayHaveCommitted(failure) && !isRetryableTransactionFailure(failure)) {
                throw failure;
            }
            try {
                return transaction(operation);
            } catch (SQLException recoveryFailure) {
                failure.addSuppressed(recoveryFailure);
                throw failure;
            }
        }
    }

    private <T> T transaction(SqlCall<T> operation) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T result = operation.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    private static boolean mayHaveCommitted(SQLException failure) {
        String state = failure.getSQLState();
        return state != null && (state.startsWith("08") || state.equals("40003") || state.equals("08007"));
    }

    private static boolean isRetryableTransactionFailure(SQLException failure) {
        String state = failure.getSQLState();
        return "40001".equals(state) || "40P01".equals(state);
    }

    @FunctionalInterface
    private interface SqlCall<T> {
        T execute(Connection connection) throws SQLException;
    }
}
