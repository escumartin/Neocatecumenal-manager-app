package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateWordSeries;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingId;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingRef;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPolicy;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTypeRules;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.WeeklyRecurrence;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventSeriesBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.SeriesOccurrence;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class CreateWordSeriesService implements CreateWordSeries {

    private static final Logger log = LoggerFactory.getLogger(CreateWordSeriesService.class);

    private final SpacesApi spaces;
    private final EventDetailsAssembler assembler;
    private final EventRepository events;
    private final CommunityGuard guard;
    private final Clock clock;

    public CreateWordSeriesService(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
            Clock clock) {
        this.spaces = spaces;
        this.assembler = new EventDetailsAssembler(spaces);
        this.events = events;
        this.guard = new CommunityGuard(communities);
        this.clock = clock;
    }

    @Override
    @Transactional
    public EventDetails create(Actor actor, CommunityId requestedCommunity, EventType type, EventTitle title,
            EventSchedule schedule, EventPlace place, EventContentFields fields, WeeklyRecurrence recurrence) {
        CommunityId community = EventPolicy.actingCommunity(actor, requestedCommunity);
        if (type != EventType.WORD) {
            throw new AgendaFieldInvalid("recurrence", "RECURRENCE_NOT_ALLOWED");
        }
        SeriesId series = new SeriesId(UUID.randomUUID());
        EventContent content = new WordContent(((WordContent) fields.contentFor(type, null)).readings(), series);
        EventTypeRules.of(type).validate(title, schedule, place, content);
        LocalDateTime now = LocalDateTime.now(clock);
        Event.requireStartInFuture(schedule, now);
        List<LocalDate> dates = recurrence.dates(schedule.firstDate());
        guard.lockForShare(community, Set.of());
        guard.requireActive(community);
        EventSchedule.SingleDay first = (EventSchedule.SingleDay) schedule;
        EventPlace.RoomPlace room = (EventPlace.RoomPlace) place;
        Map<EventId, LocalDate> occurrences = new LinkedHashMap<>();
        dates.forEach(date -> occurrences.put(new EventId(UUID.randomUUID()), date));
        EventBookingResult.Booked booked = book(actor, community, title, first.slot(), room, recurrence, occurrences);
        List<Event> saved = events.saveAll(occurrences.entrySet().stream()
                .map(occurrence -> Event.create(occurrence.getKey(), actor, community, type, title,
                        new EventSchedule.SingleDay(occurrence.getValue(), first.slot()), room, content,
                        bookingOf(booked, occurrence.getKey()), now, clock.instant()))
                .toList());
        log.atInfo().addKeyValue("seriesId", series.value()).addKeyValue("occurrences", saved.size())
                .log("Serie de Palabras registrada");
        return assembler.assemble(actor, saved.getFirst());
    }

    private EventBookingResult.Booked book(Actor actor, CommunityId community, EventTitle title, TimeSlot slot,
            EventPlace.RoomPlace room, WeeklyRecurrence recurrence, Map<EventId, LocalDate> occurrences) {
        EventBookingResult result = spaces.requestSeriesForEvents(new EventSeriesBookingCommand(
                room.roomId().value(), community.value(), actor.userId().value(),
                occurrences.entrySet().stream()
                        .map(occurrence -> new SeriesOccurrence(occurrence.getKey().value(), occurrence.getValue()))
                        .toList(),
                slot.start(), slot.end(), recurrence.until(), title.value()));
        return switch (result) {
            case EventBookingResult.Booked booked -> booked;
            case EventBookingResult.Occupied occupied -> throw EventPlacements.roomOccupied(occupied.conflicts());
            case EventBookingResult.RoomUnavailable unavailable ->
                throw EventPlacements.roomUnavailable(unavailable.reason());
        };
    }

    private static EventBookingRef bookingOf(EventBookingResult.Booked booked, EventId id) {
        return new EventBookingRef.RoomBookingRef(new BookingRequestId(booked.bookingRequestId()),
                Optional.of(new BookingId(booked.bookingIdsByEvent().get(id.value()))));
    }
}
