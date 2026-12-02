package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTextsCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTexts;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPolicy;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesId;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class EditSeriesTextsService implements EditSeriesTexts {

    private static final Logger log = LoggerFactory.getLogger(EditSeriesTextsService.class);

    private final EventDetailsAssembler assembler;
    private final EventRepository events;
    private final CommunityGuard guard;
    private final Clock clock;

    public EditSeriesTextsService(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
            Clock clock) {
        this.assembler = new EventDetailsAssembler(spaces);
        this.events = events;
        this.guard = new CommunityGuard(communities);
        this.clock = clock;
    }

    @Override
    @Transactional
    public EventDetails edit(Actor actor, EventId id, EditSeriesTextsCommand command) {
        Event event = events.findById(id).orElseThrow(EventNotFound::new);
        EventPolicy.requireCanManage(actor, event);
        SeriesId series = event.seriesId()
                .orElseThrow(() -> new AgendaFieldInvalid("scope", "RECURRENCE_NOT_ALLOWED"));
        if (event.version() != command.version()) {
            throw new ConcurrentModification();
        }
        guard.requireActive(event.communityId());
        event.requireSeriesScheduleUnchanged(command.claim());
        Optional<Readings> readings = command.content().seriesReadings();
        LocalDateTime now = LocalDateTime.now(clock);
        List<Event> changed = new ArrayList<>();
        event.editTexts(actor, command.title(), readings, now);
        changed.add(event);
        for (Event occurrence : events.findFutureInSeries(series, now)) {
            if (!occurrence.id().equals(event.id())
                    && !occurrence.schedule().firstDate().isBefore(event.schedule().firstDate())) {
                occurrence.editTexts(actor, command.title(), readings, now);
                changed.add(occurrence);
            }
        }
        events.saveAll(changed);
        log.atInfo().addKeyValue("eventId", event.id().value()).addKeyValue("occurrences", changed.size())
                .log("Textos de la serie editados");
        return assembler.assemble(actor, event);
    }
}
