package com.partnr.bank.app;

import java.util.List;

public record ProjectionStatusResponse(
        long totalEventsInStore,
        List<ProjectionStatusItem> projections
) {
}
