package io.github.escumartin.neocatecumenal.news.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

public final class RetentionCutoff {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private RetentionCutoff() {
    }

    public static Instant at(Clock clock) {
        return clock.instant().atZone(MADRID).minusYears(1).toInstant();
    }
}
