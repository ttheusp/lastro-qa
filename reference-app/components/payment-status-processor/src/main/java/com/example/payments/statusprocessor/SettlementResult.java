package com.example.payments.statusprocessor;

import java.time.Instant;

/** Payload de settlement.result.v1 (contrato em settlement-simulator/contracts/events). */
public record SettlementResult(String eventId, String paymentId, String result, String reason, Instant settledAt) { }
