package com.example.payments.consent.api;

import com.example.payments.consent.domain.ConsentType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.OffsetDateTime;

public record CreateConsentRequest(
        @NotNull ConsentType type,
        @NotNull @Pattern(regexp = "^\\d{1,16}\\.\\d{2}$") String maxAmountPerPayment,
        @NotNull OffsetDateTime expirationDateTime) {
}
