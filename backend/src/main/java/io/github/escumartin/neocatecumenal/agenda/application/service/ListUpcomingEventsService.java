package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetailsPage;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.ListUpcomingEvents;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventPage;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPolicy;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class ListUpcomingEventsService implements ListUpcomingEvents {

    private static final Logger log = LoggerFactory.getLogger(ListUpcomingEventsService.class);

    private final EventDetailsAssembler assembler;
    private final EventRepository events;
    private final Clock clock;

    public ListUpcomingEventsService(SpacesApi spaces, EventRepository events, Clock clock) {
        this.assembler = new EventDetailsAssembler(spaces);
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public EventDetailsPage list(Actor actor, CommunityId requestedCommunity, int page, int size) {
        CommunityId community = EventPolicy.listingCommunity(actor, requestedCommunity);
        EventPage found = events.findUpcoming(community, LocalDateTime.now(clock), page, size);
        List<EventDetails> items = assembler.assemble(actor, found.items());
        log.atDebug().addKeyValue("items", items.size()).addKeyValue("total", found.total())
                .log("Eventos próximos listados");
        return new EventDetailsPage(items, found.page(), found.size(), found.total());
    }
}
