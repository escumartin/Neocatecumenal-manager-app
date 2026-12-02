package io.github.escumartin.neocatecumenal.agenda.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateWordSeries;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTexts;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.GetEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.ListUpcomingEvents;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.generated.api.EventsApi;
import io.github.escumartin.neocatecumenal.generated.model.Event;
import io.github.escumartin.neocatecumenal.generated.model.EventPage;
import io.github.escumartin.neocatecumenal.generated.model.UpdateEvent;
import java.net.URI;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class EventsController implements EventsApi {

    private final ActorResolver actors;
    private final CreateEvent createEvent;
    private final CreateWordSeries createWordSeries;
    private final GetEvent getEvent;
    private final ListUpcomingEvents listUpcomingEvents;
    private final EditEvent editEvent;
    private final EditSeriesTexts editSeriesTexts;
    private final DeleteEvent deleteEvent;

    EventsController(ActorResolver actors, CreateEvent createEvent, CreateWordSeries createWordSeries,
            GetEvent getEvent, ListUpcomingEvents listUpcomingEvents, EditEvent editEvent,
            EditSeriesTexts editSeriesTexts, DeleteEvent deleteEvent) {
        this.actors = actors;
        this.createEvent = createEvent;
        this.createWordSeries = createWordSeries;
        this.getEvent = getEvent;
        this.listUpcomingEvents = listUpcomingEvents;
        this.editEvent = editEvent;
        this.editSeriesTexts = editSeriesTexts;
        this.deleteEvent = deleteEvent;
    }

    @Override
    public ResponseEntity<Event> createEvent(io.github.escumartin.neocatecumenal.generated.model.CreateEvent body) {
        Actor actor = actors.currentActor();
        CommunityId community = actors.requestedCommunity(actor, body.getCommunityId()).orElse(null);
        var type = EventsMapper.toType(body.getType());
        var title = EventsMapper.toTitle(body.getTitle());
        var schedule = EventsMapper.toSchedule(body);
        var place = EventsMapper.toPlace(body);
        var fields = EventsMapper.toContentFields(body);
        var created = EventsMapper.toRecurrence(body)
                .map(recurrence -> createWordSeries.create(actor, community, type, title, schedule, place, fields,
                        recurrence))
                .orElseGet(() -> createEvent.create(actor, community, type, title, schedule, place, fields));
        return ResponseEntity.created(URI.create("/api/events/" + created.event().id().value()))
                .body(EventsMapper.toResponse(created));
    }

    @Override
    public ResponseEntity<Event> getEvent(UUID eventId) {
        var found = getEvent.get(actors.currentActor(), new EventId(eventId));
        return ResponseEntity.ok(EventsMapper.toResponse(found));
    }

    @Override
    public ResponseEntity<EventPage> listUpcomingEvents(UUID communityId, Integer page, Integer size) {
        Actor actor = actors.currentActor();
        CommunityId community = actors.requestedCommunity(actor, communityId).orElse(null);
        return ResponseEntity.ok(EventsMapper.toPageResponse(listUpcomingEvents.list(actor, community, page, size)));
    }

    @Override
    public ResponseEntity<Event> updateEvent(UUID eventId, UpdateEvent body,
            io.github.escumartin.neocatecumenal.generated.model.EditScope scope) {
        Actor actor = actors.currentActor();
        if (EventsMapper.toScope(scope) == EditScope.SERIES) {
            return ResponseEntity.ok(EventsMapper.toResponse(editSeriesTexts.edit(actor, new EventId(eventId),
                    EventsMapper.toSeriesCommand(body))));
        }
        var command = new EditEventCommand(body.getVersion(), EventsMapper.toTitle(body.getTitle()),
                EventsMapper.toSchedule(body), EventsMapper.toPlace(body), EventsMapper.toContentFields(body),
                EventsMapper.timeFieldWithEndDate(body));
        return ResponseEntity.ok(EventsMapper.toResponse(editEvent.edit(actor, new EventId(eventId), command)));
    }

    @Override
    public ResponseEntity<Void> deleteEvent(UUID eventId,
            io.github.escumartin.neocatecumenal.generated.model.EditScope scope) {
        deleteEvent.delete(actors.currentActor(), new EventId(eventId), EventsMapper.toScope(scope));
        return ResponseEntity.noContent().build();
    }
}
