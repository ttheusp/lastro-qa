package com.example.payments.initiation.domain;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Identificador fim a fim fictício: "E" + 8 dígitos de participante + yyyyMMddHHmm (UTC) + 11 caracteres aleatórios = 32. */
public final class EndToEndId {

    private static final String PARTICIPANT = "99999999";
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmm").withZone(ZoneOffset.UTC);
    private static final SecureRandom RANDOM = new SecureRandom();

    private EndToEndId() { }

    public static String generate(Instant now) {
        var suffix = new StringBuilder(11);
        for (int i = 0; i < 11; i++) {
            suffix.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return "E" + PARTICIPANT + TIMESTAMP.format(now) + suffix;
    }
}
