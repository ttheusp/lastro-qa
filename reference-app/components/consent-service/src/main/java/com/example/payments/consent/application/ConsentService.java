package com.example.payments.consent.application;

import com.example.payments.consent.domain.Consent;
import com.example.payments.consent.domain.ConsentRepository;
import com.example.payments.consent.domain.ConsentStatus;
import com.example.payments.consent.domain.ConsentType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;

@Service
public class ConsentService {

    static final Duration AUTHORISATION_WINDOW = Duration.ofMinutes(5);

    private final ConsentRepository repository;
    private final Clock clock;

    public ConsentService(ConsentRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public Consent create(ConsentType type, BigDecimal maxAmountPerPayment, OffsetDateTime expirationDateTime) {
        LocalDateTime expiration = expirationDateTime.toLocalDateTime();
        return repository.save(Consent.create(type, maxAmountPerPayment, expiration, clock.instant()));
    }

    @Transactional(readOnly = true)
    public Consent get(String consentId) {
        return repository.findById(consentId).orElseThrow(() -> new ConsentNotFoundException(consentId));
    }

    @Transactional
    public Consent authorise(String consentId) {
        var consent = get(consentId);
        consent.authorise(clock.instant());
        return consent;
    }

    @Transactional
    public Consent reject(String consentId) {
        var consent = get(consentId);
        consent.reject(clock.instant());
        return consent;
    }

    @Transactional
    public Consent revoke(String consentId) {
        var consent = get(consentId);
        consent.revoke(clock.instant());
        return consent;
    }

    @Transactional
    public void consumeIfSingle(String consentId) {
        repository.findById(consentId).ifPresent(consent -> consent.consume(clock.instant()));
    }

    /** Expira consentimentos não autorizados dentro da janela e os autorizados que passaram da data de expiração. */
    @Transactional
    public int expireOverdue() {
        var now = clock.instant();
        var notAuthorisedInTime = repository.findByStatusAndCreatedAtBefore(ConsentStatus.AWAITING_AUTHORISATION, now.minus(AUTHORISATION_WINDOW));
        var pastExpiration = repository.findByStatusAndExpirationDateTimeBefore(ConsentStatus.AUTHORISED, LocalDateTime.now());
        notAuthorisedInTime.forEach(c -> c.expire(now));
        pastExpiration.forEach(c -> c.expire(now));
        return notAuthorisedInTime.size() + pastExpiration.size();
    }
}
