package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import java.util.Objects;
import java.util.Optional;

public record EventDetails(Event event, Optional<EventBookingInfo> booking, boolean canManage) {

    public EventDetails {
        Objects.requireNonNull(event);
        Objects.requireNonNull(booking);
    }
}
