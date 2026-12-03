package com.example.payments.initiation.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CreatePaymentRequest(
        @NotBlank String consentId,
        @NotNull @Pattern(regexp = "^-?\\d{1,16}\\.\\d{2}$") String amount,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @NotNull @Valid Creditor creditor) {

    public record Creditor(@NotBlank String name, @NotBlank String account) { }
}
