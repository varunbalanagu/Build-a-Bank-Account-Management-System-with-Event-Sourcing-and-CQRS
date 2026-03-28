package com.partnr.bank.domain;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;

public record SnapshotRecord(
        UUID snapshotId,
        String aggregateId,
        JsonNode snapshotData,
        int lastEventNumber
) {
}
