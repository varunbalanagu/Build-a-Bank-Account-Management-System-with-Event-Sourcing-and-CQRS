package com.partnr.bank.api;

import com.partnr.bank.app.BankAccountService;
import com.partnr.bank.app.ProjectionRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
public class AccountQueryController {
    private final BankAccountService service;

    public AccountQueryController(BankAccountService service) {
        this.service = service;
    }

    @GetMapping("/{accountId}")
    public AccountSummaryResponse getAccount(@PathVariable String accountId) {
        ProjectionRepository.AccountSummaryView view = service.getAccount(accountId);
        return new AccountSummaryResponse(
                view.accountId(),
                view.ownerName(),
                view.balance(),
                view.currency(),
                view.status()
        );
    }

    @GetMapping("/{accountId}/events")
    public List<EventItemResponse> getEvents(@PathVariable String accountId) {
        return service.getEventStream(accountId)
                .stream()
                .map(event -> new EventItemResponse(
                        event.eventId().toString(),
                        event.eventType(),
                        event.eventNumber(),
                        event.eventData(),
                        event.timestamp()
                ))
                .toList();
    }

    @GetMapping("/{accountId}/balance-at/{timestamp}")
    public BankAccountService.TimeTravelBalance balanceAt(
            @PathVariable String accountId,
            @PathVariable String timestamp
    ) {
        return service.getBalanceAt(accountId, timestamp);
    }

    @GetMapping("/{accountId}/transactions")
    public TransactionsResponse getTransactions(
            @PathVariable String accountId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize
    ) {
        ProjectionRepository.PaginatedTransactions view = service.getTransactions(accountId, page, pageSize);
        return new TransactionsResponse(
                view.currentPage(),
                view.pageSize(),
                view.totalPages(),
                view.totalCount(),
                view.items().stream()
                        .map(item -> new TransactionItemResponse(
                                item.transactionId(),
                                item.type(),
                                item.amount(),
                                item.description(),
                                item.timestamp()
                        ))
                        .toList()
        );
    }

    public record AccountSummaryResponse(
            String accountId,
            String ownerName,
            java.math.BigDecimal balance,
            String currency,
            String status
    ) {
    }

    public record EventItemResponse(
            String eventId,
            String eventType,
            int eventNumber,
            Object data,
            OffsetDateTime timestamp
    ) {
    }

    public record TransactionItemResponse(
            String transactionId,
            String type,
            java.math.BigDecimal amount,
            String description,
            OffsetDateTime timestamp
    ) {
    }

    public record TransactionsResponse(
            int currentPage,
            int pageSize,
            int totalPages,
            long totalCount,
            List<TransactionItemResponse> items
    ) {
    }
}
