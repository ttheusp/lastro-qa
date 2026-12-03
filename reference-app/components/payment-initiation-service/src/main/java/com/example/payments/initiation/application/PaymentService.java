package com.example.payments.initiation.application;

import com.example.payments.initiation.clients.ConsentClient;
import com.example.payments.initiation.clients.SettlementClient;
import com.example.payments.initiation.domain.Payment;
import com.example.payments.initiation.domain.PaymentPolicy;
import com.example.payments.initiation.domain.PaymentRepository;
import com.example.payments.initiation.domain.PaymentStatus;
import com.example.payments.initiation.messaging.PaymentEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

@Service
public class PaymentService {

    public record NewPayment(String consentId, BigDecimal amount, String currency, String creditorName, String creditorAccount) { }

    private final PaymentRepository repository;
    private final ConsentClient consentClient;
    private final SettlementClient settlementClient;
    private final PaymentPolicy policy;
    private final PaymentEventPublisher events;
    private final Clock clock;

    public PaymentService(PaymentRepository repository, ConsentClient consentClient, SettlementClient settlementClient,
                          PaymentPolicy policy, PaymentEventPublisher events, Clock clock) {
        this.repository = repository;
        this.consentClient = consentClient;
        this.settlementClient = settlementClient;
        this.policy = policy;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public Payment create(String idempotencyKey, NewPayment request) {
        var existing = repository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        var consent = consentClient.get(request.consentId());
        policy.evaluate(request.amount(), request.currency(), consent).ifPresent(reason -> {
            throw new PaymentRejectedException(reason);
        });

        var payment = repository.save(Payment.pending(idempotencyKey, request.consentId(), request.amount(), request.currency(),
                request.creditorName(), request.creditorAccount(), clock.instant()));
        events.statusChanged(payment);
        settlementClient.requestSettlement(payment);
        return payment;
    }

    @Transactional(readOnly = true)
    public Payment get(String paymentId) {
        return repository.findById(paymentId).orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    @Transactional(readOnly = true)
    public List<Payment> listByConsent(String consentId, PaymentStatus status) {
        return repository.findByConsentIdOrderByCreatedAtDesc(consentId).stream()
                .filter(p -> status == null || p.getStatus() == status)
                .toList();
    }

    @Transactional
    public Payment cancel(String paymentId) {
        var payment = get(paymentId);
        payment.cancel(clock.instant());
        repository.save(payment);
        events.statusChanged(payment);
        return payment;
    }
}
