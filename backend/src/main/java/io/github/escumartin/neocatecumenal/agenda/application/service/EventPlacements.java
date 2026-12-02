package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.Conflict;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueKind;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueNotFound;
import io.github.escumartin.neocatecumenal.spaces.EventBookingConflict;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class EventPlacements {

    private final SpacesApi spaces;

    EventPlacements(SpacesApi spaces) {
        this.spaces = spaces;
    }

    EventPlace resolve(EventPlace place) {
        if (place instanceof EventPlace.VenuePlace venue && venue.kind() == null) {
            PlaceKind kind = spaces.venueKind(venue.venueId().value()).orElseThrow(VenueNotFound::new);
            return new EventPlace.VenuePlace(venue.venueId(), VenueKind.valueOf(kind.name()));
        }
        return place;
    }

    static Set<PlaceKind> venueKinds(EventType type) {
        return type == EventType.PASSAGE ? EnumSet.of(PlaceKind.HOTEL) : EnumSet.of(PlaceKind.HOTEL,
                PlaceKind.RESTAURANT);
    }

    static Optional<EventPlacement> placementOf(EventType type, EventSchedule schedule, EventPlace place) {
        return switch (place) {
            case EventPlace.NoPlace none -> Optional.empty();
            case EventPlace.RoomPlace room when schedule instanceof EventSchedule.SingleDay day ->
                Optional.of(new EventPlacement.RoomSlot(room.roomId().value(), day.date(), day.slot().start(),
                        day.slot().end()));
            case EventPlace.RoomPlace room -> throw new AgendaFieldInvalid("place", "PLACE_NOT_ALLOWED");
            case EventPlace.VenuePlace venue -> Optional.of(new EventPlacement.VenueDays(venue.venueId().value(),
                    venueKinds(type), schedule.start(), schedule.lastDate()));
        };
    }

    static RoomOccupied roomOccupied(List<EventBookingConflict> conflicts) {
        return new RoomOccupied(conflicts.stream()
                .map(conflict -> new Conflict(conflict.date(), new TimeSlot(conflict.startTime(), conflict.endTime())))
                .toList());
    }

    static RuntimeException roomUnavailable(EventBookingResult.RoomUnavailable.Reason reason) {
        return switch (reason) {
            case NOT_FOUND -> new RoomNotFound();
            case INACTIVE -> new RoomInactive();
        };
    }

    static RuntimeException unavailable(VenueBookingResult.VenueUnavailable.Reason reason) {
        return switch (reason) {
            case NOT_FOUND -> new VenueNotFound();
            case INACTIVE -> new VenueInactive();
            case KIND_NOT_ALLOWED -> new AgendaFieldInvalid("place", "PLACE_NOT_ALLOWED");
        };
    }
}
