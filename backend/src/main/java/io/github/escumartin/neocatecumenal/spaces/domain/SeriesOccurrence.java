package io.github.escumartin.neocatecumenal.spaces.domain;

import java.time.LocalDate;
import java.util.Objects;

public record SeriesOccurrence(EventId eventId, LocalDate date) {

    public SeriesOccurrence {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(date);
    }
}
