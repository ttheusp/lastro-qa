package com.example.payments.initiation.api;

import com.example.payments.initiation.application.PaymentService;
import com.example.payments.initiation.application.PaymentService.NewPayment;
import com.example.payments.initiation.domain.PaymentStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse create(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                  @Valid @RequestBody CreatePaymentRequest request) {
        var payment = service.create(idempotencyKey, new NewPayment(request.consentId(), new BigDecimal(request.amount()),
                request.currency(), request.creditor().name(), request.creditor().account()));
        return PaymentResponse.from(payment);
    }

    @GetMapping("/{id}")
    public PaymentResponse get(@PathVariable String id) {
        return PaymentResponse.from(service.get(id));
    }

    @GetMapping
    public List<PaymentResponse> list(@RequestParam String consentId, @RequestParam(required = false) PaymentStatus status) {
        return service.listByConsent(consentId, status).stream().map(PaymentResponse::from).toList();
    }

    @PostMapping("/{id}/cancel")
    public PaymentResponse cancel(@PathVariable String id) {
        return PaymentResponse.from(service.cancel(id));
    }
}
