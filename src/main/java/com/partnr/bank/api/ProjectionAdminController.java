package com.partnr.bank.api;

import com.partnr.bank.app.BankAccountService;
import com.partnr.bank.app.ProjectionStatusResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projections")
public class ProjectionAdminController {
    private final BankAccountService service;

    public ProjectionAdminController(BankAccountService service) {
        this.service = service;
    }

    @PostMapping("/rebuild")
    public ResponseEntity<MessageResponse> rebuild() {
        service.rebuildProjections();
        return ResponseEntity.accepted().body(new MessageResponse("Projection rebuild initiated."));
    }

    @GetMapping("/status")
    public ProjectionStatusResponse status() {
        return service.projectionStatus();
    }

    public record MessageResponse(String message) {
    }
}
