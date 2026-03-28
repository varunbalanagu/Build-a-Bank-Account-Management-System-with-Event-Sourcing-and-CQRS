package com.partnr.bank.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.partnr.bank.domain.StoredEvent;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectionRepository {
    private final JdbcTemplate jdbcTemplate;

    public ProjectionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<AccountSummaryView> getAccountSummary(String accountId) {
        String sql = """
                SELECT account_id, owner_name, balance, currency, status, version
                FROM account_summaries
                WHERE account_id = ?
                """;
        return jdbcTemplate.query(sql, this::mapSummary, accountId).stream().findFirst();
    }

    public PaginatedTransactions getTransactions(String accountId, int page, int pageSize) {
        int offset = (page - 1) * pageSize;
        Long totalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transaction_history WHERE account_id = ?",
                Long.class,
                accountId
        );
        long count = totalCount == null ? 0L : totalCount;
        int totalPages = count == 0 ? 0 : (int) Math.ceil((double) count / pageSize);

        String sql = """
                SELECT transaction_id, account_id, type, amount, description, timestamp
                FROM transaction_history
                WHERE account_id = ?
                ORDER BY timestamp DESC, transaction_id DESC
                LIMIT ? OFFSET ?
                """;

        List<TransactionItem> items = jdbcTemplate.query(sql, this::mapTransaction, accountId, pageSize, offset);
        return new PaginatedTransactions(page, pageSize, totalPages, count, items);
    }

    public void applyAccountSummaryEvent(StoredEvent event) {
        JsonNode data = event.eventData();
        switch (event.eventType()) {
            case "AccountCreated" -> jdbcTemplate.update(
                    """
                    INSERT INTO account_summaries(account_id, owner_name, balance, currency, status, version)
                    VALUES (?, ?, ?, ?, 'OPEN', ?)
                    ON CONFLICT (account_id)
                    DO UPDATE SET
                        owner_name = EXCLUDED.owner_name,
                        balance = EXCLUDED.balance,
                        currency = EXCLUDED.currency,
                        status = 'OPEN',
                        version = GREATEST(account_summaries.version, EXCLUDED.version)
                    """,
                    event.aggregateId(),
                    data.get("ownerName").asText(),
                    data.get("initialBalance").decimalValue(),
                    data.get("currency").asText(),
                    (long) event.eventNumber()
            );
            case "MoneyDeposited" -> jdbcTemplate.update(
                    """
                    UPDATE account_summaries
                    SET balance = balance + ?, version = ?
                    WHERE account_id = ? AND version < ?
                    """,
                    data.get("amount").decimalValue(),
                    (long) event.eventNumber(),
                    event.aggregateId(),
                    (long) event.eventNumber()
            );
            case "MoneyWithdrawn" -> jdbcTemplate.update(
                    """
                    UPDATE account_summaries
                    SET balance = balance - ?, version = ?
                    WHERE account_id = ? AND version < ?
                    """,
                    data.get("amount").decimalValue(),
                    (long) event.eventNumber(),
                    event.aggregateId(),
                    (long) event.eventNumber()
            );
            case "AccountClosed" -> jdbcTemplate.update(
                    """
                    UPDATE account_summaries
                    SET status = 'CLOSED', version = ?
                    WHERE account_id = ? AND version < ?
                    """,
                    (long) event.eventNumber(),
                    event.aggregateId(),
                    (long) event.eventNumber()
            );
            default -> {
                // Ignore unknown events for projection resilience.
            }
        }
    }

    public void applyTransactionHistoryEvent(StoredEvent event) {
        JsonNode data = event.eventData();
        if ("MoneyDeposited".equals(event.eventType())) {
            insertTransaction(
                    data.get("transactionId").asText(),
                    event.aggregateId(),
                    "DEPOSIT",
                    data.get("amount").decimalValue(),
                    data.path("description").asText(null),
                    event.timestamp()
            );
        }
        if ("MoneyWithdrawn".equals(event.eventType())) {
            insertTransaction(
                    data.get("transactionId").asText(),
                    event.aggregateId(),
                    "WITHDRAW",
                    data.get("amount").decimalValue(),
                    data.path("description").asText(null),
                    event.timestamp()
            );
        }
    }

    public void truncateReadModels() {
        jdbcTemplate.update("TRUNCATE TABLE transaction_history");
        jdbcTemplate.update("TRUNCATE TABLE account_summaries");
    }

    private void insertTransaction(
            String transactionId,
            String accountId,
            String type,
            BigDecimal amount,
            String description,
            OffsetDateTime timestamp
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO transaction_history(transaction_id, account_id, type, amount, description, timestamp)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (transaction_id) DO NOTHING
                """,
                transactionId,
                accountId,
                type,
                amount,
                description,
                timestamp
        );
    }

    private AccountSummaryView mapSummary(ResultSet rs, int rowNum) throws SQLException {
        return new AccountSummaryView(
                rs.getString("account_id"),
                rs.getString("owner_name"),
                rs.getBigDecimal("balance"),
                rs.getString("currency"),
                rs.getString("status"),
                rs.getLong("version")
        );
    }

    private TransactionItem mapTransaction(ResultSet rs, int rowNum) throws SQLException {
        return new TransactionItem(
                rs.getString("transaction_id"),
                rs.getString("type"),
                rs.getBigDecimal("amount"),
                rs.getString("description"),
                rs.getObject("timestamp", OffsetDateTime.class)
        );
    }

    public record AccountSummaryView(
            String accountId,
            String ownerName,
            BigDecimal balance,
            String currency,
            String status,
            long version
    ) {
    }

    public record TransactionItem(
            String transactionId,
            String type,
            BigDecimal amount,
            String description,
            OffsetDateTime timestamp
    ) {
    }

    public record PaginatedTransactions(
            int currentPage,
            int pageSize,
            int totalPages,
            long totalCount,
            List<TransactionItem> items
    ) {
    }
}
