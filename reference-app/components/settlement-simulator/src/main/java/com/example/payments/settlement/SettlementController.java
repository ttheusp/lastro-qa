package com.example.payments.settlement;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class SettlementController {

    public record SettlementRequest(
            @NotBlank String paymentId,
            @NotBlank String endToEndId,
            @NotBlank @Pattern(regexp = "^\\d{1,16}\\.\\d{2}$") String amount,
            @NotBlank String currency,
            @NotBlank String creditorAccount) { }

    public record SettlementAccepted(String settlementId, String paymentId, String status) { }

    private final SettlementEngine engine;

    public SettlementController(SettlementEngine engine) {
        this.engine = engine;
    }

    @PostMapping("/settlements")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public SettlementAccepted request(@Valid @RequestBody SettlementRequest request) {
        engine.schedule(request);
        return new SettlementAccepted(UUID.randomUUID().toString(), request.paymentId(), "ACCEPTED");
    }
}
