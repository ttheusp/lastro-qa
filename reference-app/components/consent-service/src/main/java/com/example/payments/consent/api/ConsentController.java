package com.example.payments.consent.api;

import com.example.payments.consent.application.ConsentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/consents")
public class ConsentController {

    private final ConsentService service;

    public ConsentController(ConsentService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConsentResponse create(@Valid @RequestBody CreateConsentRequest request) {
        return ConsentResponse.from(service.create(request.type(), new BigDecimal(request.maxAmountPerPayment()), request.expirationDateTime()));
    }

    @GetMapping("/{id}")
    public ConsentResponse get(@PathVariable String id) {
        return ConsentResponse.from(service.get(id));
    }

    @PostMapping("/{id}/authorise")
    public ConsentResponse authorise(@PathVariable String id) {
        return ConsentResponse.from(service.authorise(id));
    }

    @PostMapping("/{id}/reject")
    public ConsentResponse reject(@PathVariable String id) {
        return ConsentResponse.from(service.reject(id));
    }

    @PostMapping("/{id}/revoke")
    public ConsentResponse revoke(@PathVariable String id) {
        return ConsentResponse.from(service.revoke(id));
    }
}
