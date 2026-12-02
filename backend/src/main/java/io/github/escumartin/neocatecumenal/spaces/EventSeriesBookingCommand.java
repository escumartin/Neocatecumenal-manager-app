package io.github.escumartin.neocatecumenal.spaces;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record EventSeriesBookingCommand(UUID roomId, UUID communityId, UUID requestedBy,
        List<SeriesOccurrence> occurrences, LocalTime startTime, LocalTime endTime, LocalDate recurrenceUntil,
        String reason) {

    public EventSeriesBookingCommand {
        Objects.requireNonNull(roomId);
        Objects.requireNonNull(communityId);
        Objects.requireNonNull(requestedBy);
        Objects.requireNonNull(startTime);
        Objects.requireNonNull(endTime);
        Objects.requireNonNull(reason);
        occurrences = List.copyOf(occurrences);
    }
}
