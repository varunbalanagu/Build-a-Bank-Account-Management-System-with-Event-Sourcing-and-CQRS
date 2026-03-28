package com.partnr.bank.app;

public record ProjectionStatusItem(
        String name,
        long lastProcessedEventNumberGlobal,
        long lag
) {
}
