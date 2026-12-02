package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.ConvivenceCalendarLock;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceContent;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceMonthTaken;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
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
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.EventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Booked;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Occupied;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.RoomUnavailable;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class CreateEventService implements CreateEvent {

    private static final Logger log = LoggerFactory.getLogger(CreateEventService.class);

    private final SpacesApi spaces;
    private final EventDetailsAssembler assembler;
    private final EventPlacements placements;
    private final EventRepository events;
    private final CommunityDirectory communities;
    private final CommunityGuard guard;
    private final ConvivenceCalendarLock calendarLock;
    private final Clock clock;

    public CreateEventService(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
            ConvivenceCalendarLock calendarLock, Clock clock) {
        this.spaces = spaces;
        this.assembler = new EventDetailsAssembler(spaces);
        this.placements = new EventPlacements(spaces);
        this.events = events;
        this.communities = communities;
        this.guard = new CommunityGuard(communities);
        this.calendarLock = calendarLock;
        this.clock = clock;
    }

    @Override
    @Transactional
    public EventDetails create(Actor actor, CommunityId requestedCommunity, EventType type, EventTitle title,
            EventSchedule schedule, EventPlace place, EventContentFields fields) {
        CommunityId community = EventPolicy.actingCommunity(actor, requestedCommunity);
        EventPlace resolved = placements.resolve(place);
        EventContent content = type == EventType.EUCHARIST ? eucharistContent(actor, community, resolved, fields)
                : fields.contentFor(type, null);
        return register(actor, community, type, title, schedule, resolved, content);
    }

    @Override
    @Transactional
    public EventDetails create(Actor actor, CommunityId requestedCommunity, EventType type, EventTitle title,
            EventSchedule schedule, EventPlace place, EventContent content) {
        CommunityId community = EventPolicy.actingCommunity(actor, requestedCommunity);
        return register(actor, community, type, title, schedule, placements.resolve(place), content);
    }

    private EventDetails register(Actor actor, CommunityId community, EventType type, EventTitle title,
            EventSchedule schedule, EventPlace resolved, EventContent content) {
        LocalDateTime now = LocalDateTime.now(clock);
        EventTypeRules.of(type).validate(title, schedule, resolved, content);
        Event.requireStartInFuture(schedule, now);
        guard.lockForShare(community, content instanceof EucharistContent eucharist ? eucharist.participants()
                : Set.of());
        guard.requireActive(community);
        if (content instanceof ConvivenceContent) {
            requireFreeMonth(community, schedule);
        }
        CommunityId owner = content instanceof EucharistContent eucharist ? eucharist.holder() : community;
        EventId id = new EventId(UUID.randomUUID());
        Optional<EventBookingRef> booking = book(actor, id, owner, type, title, schedule, resolved);
        Event saved = events.save(Event.create(id, actor, community, type, title, schedule, resolved, content,
                booking.orElse(null), now, clock.instant()));
        log.atInfo().addKeyValue("eventId", saved.id().value()).addKeyValue("type", saved.type())
                .log("Evento registrado");
        return assembler.assemble(actor, saved);
    }

    private EventContent eucharistContent(Actor actor, CommunityId acting, EventPlace place,
            EventContentFields fields) {
        Set<CommunityId> participants = fields.eucharistParticipants();
        Map<CommunityId, Integer> numbers = new HashMap<>();
        for (CommunityId participant : participants) {
            CommunityInfo info = communities.find(participant).orElseThrow(
                    () -> new AgendaFieldInvalid("participantCommunityIds", "COMMUNITY_NOT_FOUND"));
            if (!info.active()) {
                throw new AgendaFieldInvalid("participantCommunityIds", "COMMUNITY_DEACTIVATED");
            }
            numbers.put(participant, info.number());
        }
        return EucharistContent.forCreation(actor, acting, participants, fields.bookingCommunity(),
                !(place instanceof EventPlace.NoPlace), numbers);
    }

    private void requireFreeMonth(CommunityId community, EventSchedule schedule) {
        YearMonth month = YearMonth.from(schedule.firstDate());
        calendarLock.lock(community, month);
        events.findConvivenceInMonth(community, month, Optional.empty()).ifPresent(existing -> {
            throw new ConvivenceMonthTaken(existing);
        });
    }

    private Optional<EventBookingRef> book(Actor actor, EventId id, CommunityId owner, EventType type,
            EventTitle title, EventSchedule schedule, EventPlace place) {
        return switch (place) {
            case EventPlace.NoPlace none -> Optional.empty();
            case EventPlace.RoomPlace room when schedule instanceof EventSchedule.SingleDay day ->
                Optional.of(bookRoom(actor, id, owner, title, room, day));
            case EventPlace.RoomPlace room -> throw new AgendaFieldInvalid("place", "PLACE_NOT_ALLOWED");
            case EventPlace.VenuePlace venue -> Optional.of(bookVenue(id, owner, type, schedule, venue));
        };
    }

    private EventBookingRef bookRoom(Actor actor, EventId id, CommunityId owner, EventTitle title,
            EventPlace.RoomPlace room, EventSchedule.SingleDay day) {
        TimeSlot slot = day.slot();
        EventBookingResult result = spaces.requestForEvent(new EventBookingCommand(id.value(),
                room.roomId().value(), owner.value(), actor.userId().value(), day.date(), slot.start(), slot.end(),
                title.value()));
        return switch (result) {
            case Booked booked -> new EventBookingRef.RoomBookingRef(new BookingRequestId(booked.bookingRequestId()),
                    Optional.empty());
            case Occupied occupied -> throw EventPlacements.roomOccupied(occupied.conflicts());
            case RoomUnavailable unavailable -> throw EventPlacements.roomUnavailable(unavailable.reason());
        };
    }

    private EventBookingRef bookVenue(EventId id, CommunityId owner, EventType type, EventSchedule schedule,
            EventPlace.VenuePlace venue) {
        VenueBookingResult result = spaces.bookVenueForEvent(new VenueBookingCommand(id.value(),
                venue.venueId().value(), EventPlacements.venueKinds(type), owner.value(), schedule.start(),
                schedule.lastDate()));
        return switch (result) {
            case VenueBookingResult.VenueBooked booked ->
                new EventBookingRef.VenueBookingRef(new VenueBookingId(booked.venueBookingId()));
            case VenueBookingResult.VenueOccupied occupied -> throw new VenueOccupied(occupied.dates());
            case VenueBookingResult.VenueUnavailable unavailable ->
                throw EventPlacements.unavailable(unavailable.reason());
        };
    }
}
