package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesId;
import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class DeleteEventService implements DeleteEvent {

    private static final Logger log = LoggerFactory.getLogger(DeleteEventService.class);

    private final SpacesApi spaces;
    private final EventRepository events;
    private final Clock clock;

    public DeleteEventService(SpacesApi spaces, EventRepository events, Clock clock) {
        this.spaces = spaces;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void delete(Actor actor, EventId id, EditScope scope) {
        Event event = events.findById(id).orElseThrow(EventNotFound::new);
        event.requireDeletableBy(actor);
        if (scope == EditScope.SERIES) {
            deleteSeries(actor, event);
            return;
        }
        CancelOutcome outcome = event.booking()
                .map(booking -> spaces.cancelEventBooking(BookingRefs.toSpaces(booking), actor.userId().value()))
                .orElse(CancelOutcome.NOT_ACTIVE);
        events.delete(event);
        if (outcome == CancelOutcome.ALREADY_STARTED) {
            log.atWarn().addKeyValue("eventId", event.id().value())
                    .log("Evento borrado con su reserva ya iniciada");
        }
        log.atInfo().addKeyValue("eventId", event.id().value()).addKeyValue("type", event.type())
                .addKeyValue("booking", outcome).log("Evento borrado");
    }

    private void deleteSeries(Actor actor, Event event) {
        SeriesId series = event.seriesId()
                .orElseThrow(() -> new AgendaFieldInvalid("scope", "RECURRENCE_NOT_ALLOWED"));
        List<Event> future = events.findFutureInSeries(series, LocalDateTime.now(clock)).stream()
                .filter(occurrence -> !occurrence.schedule().firstDate().isBefore(event.schedule().firstDate()))
                .toList();
        CancelOutcome outcome = event.booking().map(booking -> spaces
                .cancelEventSeriesBooking(BookingRefs.toSpaces(booking), actor.userId().value()))
                .orElse(CancelOutcome.NOT_ACTIVE);
        events.deleteAll(future);
        log.atInfo().addKeyValue("eventId", event.id().value()).addKeyValue("occurrences", future.size())
                .addKeyValue("booking", outcome).log("Serie de eventos borrada");
    }
}
