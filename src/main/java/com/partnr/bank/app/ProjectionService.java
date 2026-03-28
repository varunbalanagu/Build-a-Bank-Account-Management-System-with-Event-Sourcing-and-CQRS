package com.partnr.bank.app;

import com.partnr.bank.domain.StoredEvent;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectionService {
    public static final String ACCOUNT_SUMMARIES = "AccountSummaries";
    public static final String TRANSACTION_HISTORY = "TransactionHistory";

    private final ProjectionRepository projectionRepository;
    private final ProjectionOffsetRepository offsetRepository;
    private final EventStoreRepository eventStoreRepository;

    public ProjectionService(
            ProjectionRepository projectionRepository,
            ProjectionOffsetRepository offsetRepository,
            EventStoreRepository eventStoreRepository
    ) {
        this.projectionRepository = projectionRepository;
        this.offsetRepository = offsetRepository;
        this.eventStoreRepository = eventStoreRepository;
    }

    @Transactional
    public void projectEvents(List<StoredEvent> events) {
        for (StoredEvent event : events) {
            long accountSummaryOffset = offsetRepository.getOffset(ACCOUNT_SUMMARIES);
            if (event.globalPosition() > accountSummaryOffset) {
                projectionRepository.applyAccountSummaryEvent(event);
                offsetRepository.updateOffset(ACCOUNT_SUMMARIES, event.globalPosition());
            }

            long transactionOffset = offsetRepository.getOffset(TRANSACTION_HISTORY);
            if (event.globalPosition() > transactionOffset) {
                projectionRepository.applyTransactionHistoryEvent(event);
                offsetRepository.updateOffset(TRANSACTION_HISTORY, event.globalPosition());
            }
        }
    }

    @Transactional
    public void rebuildAll() {
        projectionRepository.truncateReadModels();
        offsetRepository.resetAll();
        List<StoredEvent> allEvents = eventStoreRepository.loadAllEventsGlobalOrder();
        projectEvents(allEvents);
    }

    public ProjectionStatusResponse getStatus() {
        long totalEvents = eventStoreRepository.countAll();
        long accountOffset = offsetRepository.getOffset(ACCOUNT_SUMMARIES);
        long transactionOffset = offsetRepository.getOffset(TRANSACTION_HISTORY);

        return new ProjectionStatusResponse(
                totalEvents,
                List.of(
                        new ProjectionStatusItem(ACCOUNT_SUMMARIES, accountOffset, Math.max(totalEvents - accountOffset, 0L)),
                        new ProjectionStatusItem(TRANSACTION_HISTORY, transactionOffset, Math.max(totalEvents - transactionOffset, 0L))
                )
        );
    }
}
