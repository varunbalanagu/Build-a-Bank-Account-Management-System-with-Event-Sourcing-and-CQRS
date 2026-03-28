package com.partnr.bank.domain;

import com.fasterxml.jackson.databind.JsonNode;

public record NewEvent(
        String eventType,
        JsonNode eventData,
        int version
) {
}
