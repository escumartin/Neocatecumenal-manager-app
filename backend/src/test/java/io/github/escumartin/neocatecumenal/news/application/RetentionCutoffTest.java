package io.github.escumartin.neocatecumenal.news.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class RetentionCutoffTest {

    private static Clock clockAt(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneId.of("UTC"));
    }

    @Test
    void isOneYearBeforeNow() {
        assertThat(RetentionCutoff.at(clockAt("2026-12-02T10:00:00Z")))
                .isEqualTo(Instant.parse("2025-12-02T10:00:00Z"));
    }

    @Test
    void fromLeapDayFallsOnTheLastDayOfFebruary() {
        assertThat(RetentionCutoff.at(clockAt("2028-02-29T10:00:00Z")))
                .isEqualTo(Instant.parse("2027-02-28T10:00:00Z"));
    }

    @Test
    void ignoresTheZoneOfTheClock() {
        Clock newYork = Clock.fixed(Instant.parse("2026-10-25T12:00:00Z"), ZoneId.of("America/New_York"));

        assertThat(RetentionCutoff.at(newYork)).isEqualTo(Instant.parse("2025-10-25T11:00:00Z"));
    }

    @Test
    void keepsMadridLocalTimeWhenTheOffsetDiffersAYearAgo() {
        assertThat(RetentionCutoff.at(clockAt("2026-10-25T12:00:00Z")))
                .isEqualTo(Instant.parse("2025-10-25T11:00:00Z"));
    }
}
