package com.example.payments.consent.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** job:expire-consents (mapa do sistema). */
@Component
public class ConsentExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(ConsentExpirationJob.class);

    private final ConsentService service;

    public ConsentExpirationJob(ConsentService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${consents.expiration-job.interval:30s}")
    public void run() {
        int expired = service.expireOverdue();
        if (expired > 0) {
            log.info("{} consentimento(s) expirado(s)", expired);
        }
    }
}
