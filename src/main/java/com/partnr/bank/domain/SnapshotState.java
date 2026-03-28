package com.partnr.bank.domain;

import java.math.BigDecimal;
import java.util.Set;

public record SnapshotState(
        String ownerName,
        String currency,
        BigDecimal balance,
        boolean closed,
        int version,
        Set<String> transactionIds
) {
}
