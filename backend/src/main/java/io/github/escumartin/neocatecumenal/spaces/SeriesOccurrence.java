package io.github.escumartin.neocatecumenal.spaces;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record SeriesOccurrence(UUID eventId, LocalDate date) {

    public SeriesOccurrence {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(date);
    }
}
