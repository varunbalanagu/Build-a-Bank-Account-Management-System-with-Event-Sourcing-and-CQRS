package com.partnr.bank.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.partnr.bank.domain.AccountState;
import com.partnr.bank.domain.NewEvent;
import com.partnr.bank.domain.SnapshotRecord;
import com.partnr.bank.domain.SnapshotState;
import com.partnr.bank.domain.StoredEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BankAccountService {
    private final EventStoreRepository eventStoreRepository;
    private final SnapshotRepository snapshotRepository;
    private final ProjectionService projectionService;
    private final ProjectionRepository projectionRepository;
    private final ObjectMapper objectMapper;
    private final int snapshotInterval;

    public BankAccountService(
            EventStoreRepository eventStoreRepository,
            SnapshotRepository snapshotRepository,
            ProjectionService projectionService,
            ProjectionRepository projectionRepository,
            ObjectMapper objectMapper,
            @Value("${app.snapshot.interval:50}") int snapshotInterval
    ) {
        this.eventStoreRepository = eventStoreRepository;
        this.snapshotRepository = snapshotRepository;
        this.projectionService = projectionService;
        this.projectionRepository = projectionRepository;
        this.objectMapper = objectMapper;
        this.snapshotInterval = snapshotInterval;
    }

    @Transactional
    public void createAccount(String accountId, String ownerName, BigDecimal initialBalance, String currency) {
        if (isBlank(accountId) || isBlank(ownerName) || isBlank(currency)) {
            throw new ApiException(400, "accountId, ownerName, and currency are required.");
        }
        if (initialBalance == null || initialBalance.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(400, "initialBalance must be zero or positive.");
        }

        AccountState state = loadState(accountId);
        if (state.exists()) {
            throw new ApiException(409, "Account already exists.");
        }

        ObjectNode data = objectMapper.createObjectNode();
        data.put("ownerName", ownerName);
        data.put("initialBalance", initialBalance);
        data.put("currency", currency);

        List<StoredEvent> stored = eventStoreRepository.append(
                accountId,
                "BankAccount",
                state.version(),
                List.of(new NewEvent("AccountCreated", data, 1))
        );

        projectionService.projectEvents(stored);
        maybeCreateSnapshot(accountId, state.version() + 1);
    }

    @Transactional
    public void deposit(String accountId, BigDecimal amount, String description, String transactionId) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(400, "amount must be greater than zero.");
        }
        if (isBlank(transactionId)) {
            throw new ApiException(400, "transactionId is required.");
        }

        AccountState state = loadState(accountId);
        ensureAccountExistsAndOpen(state);

        if (state.processedTransactionIds().contains(transactionId)) {
            return;
        }

        ObjectNode data = objectMapper.createObjectNode();
        data.put("amount", amount);
        data.put("description", description);
        data.put("transactionId", transactionId);

        List<StoredEvent> stored = eventStoreRepository.append(
                accountId,
                "BankAccount",
                state.version(),
                List.of(new NewEvent("MoneyDeposited", data, 1))
        );

        projectionService.projectEvents(stored);
        maybeCreateSnapshot(accountId, state.version() + 1);
    }

    @Transactional
    public void withdraw(String accountId, BigDecimal amount, String description, String transactionId) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(400, "amount must be greater than zero.");
        }
        if (isBlank(transactionId)) {
            throw new ApiException(400, "transactionId is required.");
        }

        AccountState state = loadState(accountId);
        ensureAccountExistsAndOpen(state);

        if (state.processedTransactionIds().contains(transactionId)) {
            return;
        }

        BigDecimal resulting = state.balance().subtract(amount);
        if (resulting.compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(409, "Insufficient funds.");
        }

        ObjectNode data = objectMapper.createObjectNode();
        data.put("amount", amount);
        data.put("description", description);
        data.put("transactionId", transactionId);

        List<StoredEvent> stored = eventStoreRepository.append(
                accountId,
                "BankAccount",
                state.version(),
                List.of(new NewEvent("MoneyWithdrawn", data, 1))
        );

        projectionService.projectEvents(stored);
        maybeCreateSnapshot(accountId, state.version() + 1);
    }

    @Transactional
    public void closeAccount(String accountId, String reason) {
        AccountState state = loadState(accountId);
        ensureAccountExistsAndOpen(state);

        if (state.balance().compareTo(BigDecimal.ZERO) != 0) {
            throw new ApiException(409, "Account can be closed only when balance is zero.");
        }

        ObjectNode data = objectMapper.createObjectNode();
        data.put("reason", reason == null ? "" : reason);

        List<StoredEvent> stored = eventStoreRepository.append(
                accountId,
                "BankAccount",
                state.version(),
                List.of(new NewEvent("AccountClosed", data, 1))
        );

        projectionService.projectEvents(stored);
        maybeCreateSnapshot(accountId, state.version() + 1);
    }

    public ProjectionRepository.AccountSummaryView getAccount(String accountId) {
        return projectionRepository.getAccountSummary(accountId)
                .orElseThrow(() -> new ApiException(404, "Account not found."));
    }

    public ProjectionRepository.PaginatedTransactions getTransactions(String accountId, int page, int pageSize) {
        if (page < 1 || pageSize < 1) {
            throw new ApiException(400, "page and pageSize must be positive.");
        }

        if (projectionRepository.getAccountSummary(accountId).isEmpty()) {
            throw new ApiException(404, "Account not found.");
        }
        return projectionRepository.getTransactions(accountId, page, pageSize);
    }

    public List<StoredEvent> getEventStream(String accountId) {
        List<StoredEvent> events = eventStoreRepository.loadByAggregate(accountId, 0);
        if (events.isEmpty()) {
            throw new ApiException(404, "Account not found.");
        }
        return events;
    }

    public TimeTravelBalance getBalanceAt(String accountId, String timestampIso) {
        String normalizedTimestamp;
        try {
            normalizedTimestamp = Instant.parse(timestampIso).toString();
        } catch (DateTimeParseException ex) {
            throw new ApiException(400, "timestamp must be a valid ISO-8601 instant.");
        }

        List<StoredEvent> events = eventStoreRepository.loadByAggregateUntilTime(accountId, normalizedTimestamp);
        if (events.isEmpty()) {
            throw new ApiException(404, "No events found for account at or before timestamp.");
        }

        AccountState state = new AccountState();
        for (StoredEvent event : events) {
            state.apply(event);
        }

        return new TimeTravelBalance(accountId, state.balance(), normalizedTimestamp);
    }

    public void rebuildProjections() {
        projectionService.rebuildAll();
    }

    public ProjectionStatusResponse projectionStatus() {
        return projectionService.getStatus();
    }

    private AccountState loadState(String accountId) {
        AccountState state = new AccountState();

        int fromEventNumber = 0;
        SnapshotRecord snapshot = snapshotRepository.latestForAggregate(accountId).orElse(null);
        if (snapshot != null) {
            SnapshotState restored = restoreSnapshot(snapshot);
            state = rehydrateFromSnapshot(restored);
            fromEventNumber = snapshot.lastEventNumber();
        }

        List<StoredEvent> events = eventStoreRepository.loadByAggregate(accountId, fromEventNumber);
        for (StoredEvent event : events) {
            state.apply(event);
        }
        return state;
    }

    private AccountState rehydrateFromSnapshot(SnapshotState snapshotState) {
        AccountState state = new AccountState();
        ObjectNode created = objectMapper.createObjectNode();
        created.put("ownerName", snapshotState.ownerName());
        created.put("currency", snapshotState.currency());
        created.put("initialBalance", snapshotState.balance());
        state.apply(new StoredEvent(
                java.util.UUID.randomUUID(),
                "snapshot",
                "BankAccount",
                "AccountCreated",
                created,
                1,
                OffsetDateTime.now(),
                1,
                0
        ));

        if (snapshotState.closed()) {
            ObjectNode closed = objectMapper.createObjectNode();
            closed.put("reason", "snapshot");
            state.apply(new StoredEvent(
                    java.util.UUID.randomUUID(),
                    "snapshot",
                    "BankAccount",
                    "AccountClosed",
                    closed,
                    snapshotState.version(),
                    OffsetDateTime.now(),
                    1,
                    0
            ));
        }

        state.processedTransactionIds().clear();
        if (snapshotState.transactionIds() != null) {
            state.processedTransactionIds().addAll(snapshotState.transactionIds());
        }

        int targetVersion = snapshotState.version();
        if (targetVersion > state.version()) {
            ObjectNode noop = objectMapper.createObjectNode();
            state.apply(new StoredEvent(
                    java.util.UUID.randomUUID(),
                    "snapshot",
                    "BankAccount",
                    "SnapshotHydrated",
                    noop,
                    targetVersion,
                    OffsetDateTime.now(),
                    1,
                    0
            ));
        }
        return state;
    }

    private SnapshotState restoreSnapshot(SnapshotRecord snapshotRecord) {
        try {
            return objectMapper.treeToValue(snapshotRecord.snapshotData(), SnapshotState.class);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to deserialize snapshot", ex);
        }
    }

    private void maybeCreateSnapshot(String accountId, int currentVersion) {
        if (currentVersion % snapshotInterval != 0) {
            return;
        }
        AccountState state = loadState(accountId);

        ObjectNode snapshot = objectMapper.createObjectNode();
        snapshot.put("ownerName", state.ownerName());
        snapshot.put("currency", state.currency());
        snapshot.put("balance", state.balance());
        snapshot.put("closed", state.isClosed());
        snapshot.put("version", state.version());
        snapshot.set("transactionIds", objectMapper.valueToTree(state.processedTransactionIds()));

        snapshotRepository.upsert(accountId, snapshot, state.version());
    }

    private void ensureAccountExistsAndOpen(AccountState state) {
        if (!state.exists()) {
            throw new ApiException(404, "Account not found.");
        }
        if (state.isClosed()) {
            throw new ApiException(409, "Account is closed.");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record TimeTravelBalance(String accountId, BigDecimal balanceAt, String timestamp) {
    }
}
