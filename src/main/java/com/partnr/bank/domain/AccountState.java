package com.partnr.bank.domain;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

public class AccountState {
    private boolean exists;
    private boolean closed;
    private String ownerName;
    private String currency;
    private BigDecimal balance;
    private int version;
    private final Set<String> processedTransactionIds;

    public AccountState() {
        this.exists = false;
        this.closed = false;
        this.ownerName = null;
        this.currency = null;
        this.balance = BigDecimal.ZERO;
        this.version = 0;
        this.processedTransactionIds = new HashSet<>();
    }

    public void apply(StoredEvent event) {
        JsonNode data = event.eventData();

        switch (event.eventType()) {
            case "AccountCreated" -> {
                this.exists = true;
                this.closed = false;
                this.ownerName = data.get("ownerName").asText();
                this.currency = data.get("currency").asText();
                this.balance = data.get("initialBalance").decimalValue();
            }
            case "MoneyDeposited" -> {
                this.balance = this.balance.add(data.get("amount").decimalValue());
                this.processedTransactionIds.add(data.get("transactionId").asText());
            }
            case "MoneyWithdrawn" -> {
                this.balance = this.balance.subtract(data.get("amount").decimalValue());
                this.processedTransactionIds.add(data.get("transactionId").asText());
            }
            case "AccountClosed" -> this.closed = true;
            default -> {
                // Ignore unknown events for forward compatibility.
            }
        }

        this.version = Math.max(this.version, event.eventNumber());
    }

    public boolean exists() {
        return exists;
    }

    public boolean isClosed() {
        return closed;
    }

    public String ownerName() {
        return ownerName;
    }

    public String currency() {
        return currency;
    }

    public BigDecimal balance() {
        return balance;
    }

    public int version() {
        return version;
    }

    public Set<String> processedTransactionIds() {
        return processedTransactionIds;
    }
}
