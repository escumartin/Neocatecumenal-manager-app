package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.EventBookingConflict;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Booked;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.Occupied;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult.RoomUnavailable;
import io.github.escumartin.neocatecumenal.spaces.EventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement.RoomSlot;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement.VenueDays;
import io.github.escumartin.neocatecumenal.spaces.ReplaceEventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueBooked;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueUnavailable;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.BookRoomForEvent;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.BookVenueForEvent;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.CancelEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.ReplaceEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.RoomRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Conflict;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.Room;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomId;
import io.github.escumartin.neocatecumenal.spaces.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKindNotAllowed;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

public class ReplaceEventBookingService implements ReplaceEventBooking {

    private final RoomRepository rooms;
    private final BookingRequestRepository requests;
    private final VenueRepository venues;
    private final VenueBookingRepository venueBookings;
    private final CancelEventBooking cancel;
    private final BookRoomForEvent requestForEvent;
    private final BookVenueForEvent bookVenue;

    public ReplaceEventBookingService(RoomRepository rooms, BookingRequestRepository requests,
            VenueRepository venues, VenueBookingRepository venueBookings, CancelEventBooking cancel,
            BookRoomForEvent requestForEvent, BookVenueForEvent bookVenue) {
        this.rooms = rooms;
        this.requests = requests;
        this.venues = venues;
        this.venueBookings = venueBookings;
        this.cancel = cancel;
        this.requestForEvent = requestForEvent;
        this.bookVenue = bookVenue;
    }

    @Override
    @Transactional
    public ReplaceResult replace(ReplaceEventBookingCommand command) {
        if (command.next().isPresent()) {
            Optional<ReplaceResult> blocked = blocker(command.eventId(), command.next().get());
            if (blocked.isPresent()) {
                return blocked.get();
            }
        }
        if (command.current().map(current -> cancel.cancel(current, command.changedBy()))
                .filter(outcome -> outcome == CancelOutcome.ALREADY_STARTED).isPresent()) {
            return new ReplaceResult.AlreadyStarted();
        }
        if (command.next().isEmpty()) {
            return new ReplaceResult.Replaced(Optional.empty());
        }
        return switch (command.next().get()) {
            case RoomSlot slot -> bookRoom(command, slot);
            case VenueDays days -> bookVenueDays(command, days);
        };
    }

    private Optional<ReplaceResult> blocker(UUID eventId, EventPlacement next) {
        return switch (next) {
            case RoomSlot slot -> roomBlocker(eventId, slot);
            case VenueDays days -> venueBlocker(eventId, days);
        };
    }

    private Optional<ReplaceResult> roomBlocker(UUID eventId, RoomSlot slot) {
        Optional<Room> found = rooms.findByIdForBooking(new RoomId(slot.roomId()));
        if (found.isEmpty()) {
            return Optional.of(new ReplaceResult.RoomUnavailable(RoomUnavailable.Reason.NOT_FOUND));
        }
        if (!found.get().active()) {
            return Optional.of(new ReplaceResult.RoomUnavailable(RoomUnavailable.Reason.INACTIVE));
        }
        List<Conflict> conflicts = requests.findConflicts(found.get().id(), List.of(slot.date()),
                new TimeSlot(slot.startTime(), slot.endTime()), Optional.of(new EventId(eventId)));
        if (conflicts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ReplaceResult.Occupied(conflicts.stream()
                .map(conflict -> new EventBookingConflict(conflict.date(), conflict.slot().start(),
                        conflict.slot().end()))
                .toList()));
    }

    private Optional<ReplaceResult> venueBlocker(UUID eventId, VenueDays days) {
        Optional<Venue> found = venues.findByIdForBooking(new VenueId(days.venueId()));
        if (found.isEmpty()) {
            return Optional.of(new ReplaceResult.VenueUnavailable(VenueUnavailable.Reason.NOT_FOUND));
        }
        Venue venue = found.get();
        if (!venue.active()) {
            return Optional.of(new ReplaceResult.VenueUnavailable(VenueUnavailable.Reason.INACTIVE));
        }
        try {
            venue.requireKindIn(VenueKinds.of(days.allowedKinds()));
        } catch (VenueKindNotAllowed notAllowed) {
            return Optional.of(new ReplaceResult.VenueUnavailable(VenueUnavailable.Reason.KIND_NOT_ALLOWED));
        }
        List<LocalDate> conflicts = venueBookings.findConflicts(venue.id(), days.firstDate(), days.lastDate(),
                Optional.of(new EventId(eventId)));
        if (conflicts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ReplaceResult.VenueOccupied(conflicts));
    }

    private ReplaceResult bookRoom(ReplaceEventBookingCommand command, RoomSlot slot) {
        EventBookingResult result = requestForEvent.requestForEvent(new EventBookingCommand(command.eventId(),
                slot.roomId(), command.communityId(), command.changedBy(), slot.date(), slot.startTime(),
                slot.endTime(), command.reason()));
        return switch (result) {
            case Booked booked -> new ReplaceResult.Replaced(Optional.of(
                    new RoomBookingRef(booked.bookingRequestId(), Optional.empty())));
            case Occupied occupied -> new ReplaceResult.Occupied(occupied.conflicts());
            case RoomUnavailable unavailable -> new ReplaceResult.RoomUnavailable(unavailable.reason());
        };
    }

    private ReplaceResult bookVenueDays(ReplaceEventBookingCommand command, VenueDays days) {
        VenueBookingResult result = bookVenue.bookVenue(new VenueBookingCommand(command.eventId(), days.venueId(),
                days.allowedKinds(), command.communityId(), days.startsAt(), days.lastDate()));
        return switch (result) {
            case VenueBooked booked -> new ReplaceResult.Replaced(Optional.<EventBookingRef>of(
                    new VenueBookingRef(booked.venueBookingId())));
            case VenueOccupied occupied -> new ReplaceResult.VenueOccupied(occupied.dates());
            case VenueUnavailable unavailable -> new ReplaceResult.VenueUnavailable(unavailable.reason());
        };
    }
}
