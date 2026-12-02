package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.ConvivenceCalendarLock;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceMonthTaken;
import io.github.escumartin.neocatecumenal.agenda.domain.EditOutcome;
import io.github.escumartin.neocatecumenal.agenda.domain.EucharistContent;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventAlreadyStarted;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContent;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPolicy;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.ReplaceEventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import io.github.escumartin.neocatecumenal.spaces.TransferOutcome;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class EditEventService implements EditEvent {

    private static final Logger log = LoggerFactory.getLogger(EditEventService.class);

    private final SpacesApi spaces;
    private final EventDetailsAssembler assembler;
    private final EventPlacements placements;
    private final EventRepository events;
    private final CommunityDirectory communities;
    private final CommunityGuard guard;
    private final ConvivenceCalendarLock calendarLock;
    private final Clock clock;

    public EditEventService(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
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
    public EventDetails edit(Actor actor, EventId id, EditEventCommand command) {
        Event event = events.findById(id).orElseThrow(EventNotFound::new);
        EventPolicy.requireCanManage(actor, event);
        if (command.timeFieldWithEndDate() != null && event.type() != EventType.EUCHARIST
                && event.type() != EventType.WORD) {
            throw new AgendaFieldInvalid(command.timeFieldWithEndDate(), "FIELD_NOT_ALLOWED");
        }
        if (event.version() != command.version()) {
            throw new ConcurrentModification();
        }
        if (event.type() != EventType.EUCHARIST) {
            guard.requireActive(event.communityId());
        }
        EventPlace place = placements.resolve(command.place());
        EventContent content = contentOf(actor, event, command.content());
        EditOutcome outcome = event.edit(actor, command.title(), command.schedule(), place, content,
                LocalDateTime.now(clock));
        if (event.type() == EventType.CONVIVENCE) {
            requireFreeMonth(event, command.schedule());
        }
        switch (outcome) {
            case EditOutcome.Rescheduled rescheduled -> replaceBooking(actor, event, rescheduled);
            case EditOutcome.HolderChanged changed -> transferBooking(event, changed);
            case EditOutcome.TextsOnly texts -> {
            }
        }
        Event saved = events.save(event);
        log.atInfo().addKeyValue("eventId", saved.id().value()).addKeyValue("type", saved.type())
                .addKeyValue("outcome", outcome.getClass().getSimpleName()).log("Evento editado");
        return assembler.assemble(actor, saved);
    }

    private void transferBooking(Event event, EditOutcome.HolderChanged changed) {
        event.booking().ifPresent(booking -> {
            TransferOutcome outcome = spaces.transferEventBooking(BookingRefs.toSpaces(booking),
                    changed.newHolder().value());
            if (outcome == TransferOutcome.ALREADY_STARTED) {
                throw new EventAlreadyStarted();
            }
        });
    }

    private void replaceBooking(Actor actor, Event event, EditOutcome.Rescheduled rescheduled) {
        ReplaceResult result = spaces.replaceEventBooking(new ReplaceEventBookingCommand(event.id().value(),
                event.booking().map(BookingRefs::toSpaces),
                EventPlacements.placementOf(event.type(), rescheduled.schedule(), rescheduled.place()),
                event.communityId().value(), actor.userId().value(), event.title().value()));
        switch (result) {
            case ReplaceResult.Replaced replaced -> replaced.booking().map(BookingRefs::toDomain)
                    .ifPresentOrElse(event::attach, event::detachBooking);
            case ReplaceResult.Occupied occupied -> throw EventPlacements.roomOccupied(occupied.conflicts());
            case ReplaceResult.VenueOccupied occupied -> throw new VenueOccupied(occupied.dates());
            case ReplaceResult.AlreadyStarted started -> throw new EventAlreadyStarted();
            case ReplaceResult.RoomUnavailable unavailable ->
                throw EventPlacements.roomUnavailable(unavailable.reason());
            case ReplaceResult.VenueUnavailable unavailable ->
                throw EventPlacements.unavailable(unavailable.reason());
        }
    }

    private EventContent contentOf(Actor actor, Event event, EventContentFields fields) {
        if (event.type() != EventType.EUCHARIST) {
            return fields.contentFor(event.type(), event.content());
        }
        EucharistContent current = (EucharistContent) event.content();
        Set<CommunityId> participants = fields.eucharistParticipants();
        Map<CommunityId, Integer> numbers = new HashMap<>();
        participants.stream().sorted(Comparator.comparing(community -> community.value().toString()))
                .forEach(community -> {
                    if (!current.participants().contains(community) && !communities.lockForShare(community)) {
                        throw new AgendaFieldInvalid("participantCommunityIds", "COMMUNITY_NOT_FOUND");
                    }
                    CommunityInfo info = communities.find(community).orElseThrow(
                            () -> new AgendaFieldInvalid("participantCommunityIds", "COMMUNITY_NOT_FOUND"));
                    if (!info.active() && !current.participants().contains(community)) {
                        throw new AgendaFieldInvalid("participantCommunityIds", "COMMUNITY_DEACTIVATED");
                    }
                    numbers.put(community, info.number());
                });
        return current.withParticipants(actor, participants, numbers);
    }

    private void requireFreeMonth(Event event, EventSchedule schedule) {
        YearMonth month = YearMonth.from(schedule.firstDate());
        calendarLock.lock(event.communityId(), month);
        events.findConvivenceInMonth(event.communityId(), month, Optional.of(event.id())).ifPresent(existing -> {
            throw new ConvivenceMonthTaken(existing);
        });
    }
}
