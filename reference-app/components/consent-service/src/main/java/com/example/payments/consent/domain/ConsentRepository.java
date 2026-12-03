package com.example.payments.consent.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

public interface ConsentRepository extends JpaRepository<Consent, String> {

    List<Consent> findByStatusAndCreatedAtBefore(ConsentStatus status, Instant createdBefore);

    List<Consent> findByStatusAndExpirationDateTimeBefore(ConsentStatus status, LocalDateTime expiresBefore);
}
