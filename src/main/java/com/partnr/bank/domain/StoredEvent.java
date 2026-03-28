package com.partnr.bank.domain;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.util.UUID;

public record StoredEvent(
        UUID eventId,
        String aggregateId,
        String aggregateType,
        String eventType,
        JsonNode eventData,
        int eventNumber,
        OffsetDateTime timestamp,
        int version,
        long globalPosition
) {
}
