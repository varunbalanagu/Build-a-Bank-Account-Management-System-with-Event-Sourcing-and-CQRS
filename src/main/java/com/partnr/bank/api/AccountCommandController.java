package com.partnr.bank.api;

import com.partnr.bank.app.BankAccountService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
public class AccountCommandController {
    private final BankAccountService service;

    public AccountCommandController(BankAccountService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Void> create(@Valid @RequestBody CreateAccountRequest request) {
        service.createAccount(request.accountId(), request.ownerName(), request.initialBalance(), request.currency());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{accountId}/deposit")
    public ResponseEntity<Void> deposit(@PathVariable String accountId, @Valid @RequestBody MoneyCommandRequest request) {
        service.deposit(accountId, request.amount(), request.description(), request.transactionId());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{accountId}/withdraw")
    public ResponseEntity<Void> withdraw(@PathVariable String accountId, @Valid @RequestBody MoneyCommandRequest request) {
        service.withdraw(accountId, request.amount(), request.description(), request.transactionId());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/{accountId}/close")
    public ResponseEntity<Void> close(@PathVariable String accountId, @Valid @RequestBody CloseAccountRequest request) {
        service.closeAccount(accountId, request.reason());
        return ResponseEntity.accepted().build();
    }

    public record CreateAccountRequest(
            @NotBlank String accountId,
            @NotBlank String ownerName,
            @NotNull @DecimalMin(value = "0.0") BigDecimal initialBalance,
            @NotBlank String currency
    ) {
    }

    public record MoneyCommandRequest(
            @NotNull @DecimalMin(value = "0.0001") BigDecimal amount,
            String description,
            @NotBlank String transactionId
    ) {
    }

    public record CloseAccountRequest(
            String reason
    ) {
    }
}
