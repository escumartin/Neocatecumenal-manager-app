package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventBookingInfo;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.Event;
import io.github.escumartin.neocatecumenal.agenda.domain.EventBookingStatus;
import io.github.escumartin.neocatecumenal.agenda.domain.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingView;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import java.util.List;
import java.util.Map;

final class EventDetailsAssembler {

    private final SpacesApi spaces;

    EventDetailsAssembler(SpacesApi spaces) {
        this.spaces = spaces;
    }

    EventDetails assemble(Actor actor, Event event) {
        return assemble(actor, List.of(event)).getFirst();
    }

    List<EventDetails> assemble(Actor actor, List<Event> events) {
        List<EventBookingRef> refs = events.stream().flatMap(event -> event.booking().stream())
                .map(BookingRefs::toSpaces).distinct().toList();
        Map<EventBookingRef, EventBookingView> views = refs.isEmpty() ? Map.of() : spaces.eventBookings(refs);
        return events.stream().map(event -> new EventDetails(event,
                event.booking().map(BookingRefs::toSpaces).map(views::get).map(EventDetailsAssembler::infoOf),
                event.canManage(actor))).toList();
    }

    private static EventBookingInfo infoOf(EventBookingView view) {
        return new EventBookingInfo(EventBookingStatus.valueOf(view.state().name()), view.rejectionReason(),
                PlaceKind.valueOf(view.placeKind().name()), view.placeId(), view.placeName(),
                new CommunityId(view.holderCommunityId()));
    }
}
