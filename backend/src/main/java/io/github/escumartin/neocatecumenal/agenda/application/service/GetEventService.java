package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.GetEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPolicy;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import org.springframework.transaction.annotation.Transactional;

public class GetEventService implements GetEvent {

    private final EventDetailsAssembler assembler;
    private final EventRepository events;

    public GetEventService(SpacesApi spaces, EventRepository events) {
        this.assembler = new EventDetailsAssembler(spaces);
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public EventDetails get(Actor actor, EventId id) {
        Event event = events.findById(id).orElseThrow(EventNotFound::new);
        EventPolicy.requireCanView(actor, event);
        return assembler.assemble(actor, event);
    }
}
