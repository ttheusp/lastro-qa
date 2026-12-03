package com.example.payments.testesruins;

import com.example.payments.initiation.application.PaymentRejectedException;
import com.example.payments.initiation.application.PaymentService;
import com.example.payments.initiation.application.PaymentService.NewPayment;
import com.example.payments.initiation.clients.ConsentClient;
import com.example.payments.initiation.clients.SettlementClient;
import com.example.payments.initiation.domain.Payment;
import com.example.payments.initiation.domain.PaymentPolicy;
import com.example.payments.initiation.domain.PaymentPolicy.ConsentSnapshot;
import com.example.payments.initiation.domain.PaymentRepository;
import com.example.payments.initiation.domain.PaymentStatus;
import com.example.payments.initiation.domain.RejectionReason;
import com.example.payments.initiation.messaging.PaymentEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PaymentServiceTest {

    static Payment criado;

    PaymentRepository repository;
    ConsentClient consentClient;
    SettlementClient settlementClient;
    PaymentPolicy policy;
    PaymentEventPublisher events;
    PaymentService service;

    @BeforeEach
    void setup() {
        repository = mock(PaymentRepository.class);
        consentClient = mock(ConsentClient.class);
        settlementClient = mock(SettlementClient.class);
        policy = mock(PaymentPolicy.class);
        events = mock(PaymentEventPublisher.class);
        service = new PaymentService(repository, consentClient, settlementClient, policy, events, Clock.systemUTC());
        when(repository.findByIdempotencyKey(any())).thenReturn(Optional.empty());
        when(consentClient.get(any())).thenReturn(new ConsentSnapshot("consent-001", "AUTHORISED", new BigDecimal("1000.00"), Instant.now().plusSeconds(3600)));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @Order(1)
    void criaPagamento() {
        when(policy.evaluate(any(), any(), any())).thenReturn(Optional.empty());
        criado = service.create("key-001", new NewPayment("consent-001", new BigDecimal("150.00"), "BRL", "Loja", "0001-1"));
        assertNotNull(criado);
        verify(repository).save(any());
    }

    @Test
    @Order(2)
    void cancelaPagamento() {
        when(repository.findById("x")).thenReturn(Optional.of(criado));
        Payment cancelado = service.cancel("x");
        assertEquals(PaymentStatus.CANCELLED, cancelado.getStatus());
    }

    @Test
    @Order(3)
    void rejeitaPagamento() {
        when(policy.evaluate(any(), any(), any())).thenReturn(Optional.of(RejectionReason.AMOUNT_ABOVE_CONSENT_LIMIT));
        try {
            service.create("key-002", new NewPayment("consent-001", new BigDecimal("5000.00"), "BRL", "Loja", "0001-1"));
        } catch (PaymentRejectedException e) {
            // ok
        }
    }

    @Test
    @Order(4)
    void publicaEvento() throws InterruptedException {
        when(policy.evaluate(any(), any(), any())).thenReturn(Optional.empty());
        service.create("key-003", new NewPayment("consent-001", new BigDecimal("150.00"), "BRL", "Loja", "0001-1"));
        Thread.sleep(2000);
        verify(events).statusChanged(any());
    }
}
