package io.github.escumartin.neocatecumenal.agenda.application;

import io.github.escumartin.neocatecumenal.spaces.BookingRequestState;
import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.EventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingResult;
import io.github.escumartin.neocatecumenal.spaces.EventBookingState;
import io.github.escumartin.neocatecumenal.spaces.EventBookingView;
import io.github.escumartin.neocatecumenal.spaces.EventPlacement;
import io.github.escumartin.neocatecumenal.spaces.EventSeriesBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.PlaceKind;
import io.github.escumartin.neocatecumenal.spaces.ReplaceEventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import io.github.escumartin.neocatecumenal.spaces.TransferOutcome;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class FakeSpaces implements SpacesApi {

    static final UUID ROOM_ID = UUID.randomUUID();
    static final String ROOM_NAME = "Main hall";

    final List<EventBookingCommand> commands = new ArrayList<>();
    final Map<UUID, EventBookingView> views = new HashMap<>();
    final List<ReplaceEventBookingCommand> replacements = new ArrayList<>();
    final List<EventBookingRef> cancelled = new ArrayList<>();
    final List<VenueBookingCommand> venueCommands = new ArrayList<>();
    final List<Transfer> transfers = new ArrayList<>();
    final Map<UUID, PlaceKind> venueKinds = new HashMap<>();
    final List<EventSeriesBookingCommand> seriesCommands = new ArrayList<>();
    final List<EventBookingRef> cancelledSeries = new ArrayList<>();
    final List<List<EventBookingRef>> bookingQueries = new ArrayList<>();
    int venueKindLookups;
    UUID nextBookingRequestId = UUID.randomUUID();
    EventBookingResult result;
    ReplaceResult replaceResult;
    CancelOutcome cancelOutcome = CancelOutcome.CANCELLED;
    TransferOutcome transferOutcome = TransferOutcome.TRANSFERRED;
    VenueBookingResult venueResult;
    UUID holder = UUID.randomUUID();

    record Transfer(EventBookingRef ref, UUID community) {
    }

    FakeSpaces() {
        result = new EventBookingResult.Booked(nextBookingRequestId);
    }

    void book(UUID bookingRequestId, EventBookingState state) {
        views.put(bookingRequestId, new EventBookingView(state, Optional.empty(), PlaceKind.ROOM, ROOM_ID,
                ROOM_NAME, holder));
    }

    void bookVenue(UUID venueBookingId, UUID venueId, PlaceKind kind, EventBookingState state) {
        views.put(venueBookingId, new EventBookingView(state, Optional.empty(), kind, venueId, "Venue " + kind,
                holder));
    }

    void reject(UUID bookingRequestId, String reason) {
        views.put(bookingRequestId, new EventBookingView(EventBookingState.REJECTED, Optional.of(reason),
                PlaceKind.ROOM, ROOM_ID, ROOM_NAME, holder));
    }

    @Override
    public EventBookingResult requestForEvent(EventBookingCommand command) {
        commands.add(command);
        if (result instanceof EventBookingResult.Booked booked) {
            book(booked.bookingRequestId(), EventBookingState.PENDING);
        }
        return result;
    }

    @Override
    public EventBookingResult requestSeriesForEvents(EventSeriesBookingCommand command) {
        seriesCommands.add(command);
        if (!(result instanceof EventBookingResult.Booked booked)) {
            return result;
        }
        book(booked.bookingRequestId(), EventBookingState.PENDING);
        Map<UUID, UUID> bookingIdsByEvent = new HashMap<>();
        command.occurrences().forEach(occurrence -> bookingIdsByEvent.put(occurrence.eventId(), UUID.randomUUID()));
        return new EventBookingResult.Booked(booked.bookingRequestId(), bookingIdsByEvent);
    }

    @Override
    public VenueBookingResult bookVenueForEvent(VenueBookingCommand command) {
        venueCommands.add(command);
        if (venueResult != null) {
            return venueResult;
        }
        UUID booked = UUID.randomUUID();
        bookVenue(booked, command.venueId(), venueKinds.getOrDefault(command.venueId(), PlaceKind.HOTEL),
                EventBookingState.CONFIRMED);
        return new VenueBookingResult.VenueBooked(booked);
    }

    @Override
    public Optional<PlaceKind> venueKind(UUID venueId) {
        venueKindLookups++;
        return Optional.ofNullable(venueKinds.get(venueId));
    }

    @Override
    public ReplaceResult replaceEventBooking(ReplaceEventBookingCommand command) {
        replacements.add(command);
        if (replaceResult != null) {
            return replaceResult;
        }
        command.current().ifPresent(current -> {
            if (current instanceof EventBookingRef.RoomBookingRef room) {
                book(room.bookingRequestId(), EventBookingState.CANCELLED);
            }
        });
        if (command.next().isEmpty()) {
            return new ReplaceResult.Replaced(Optional.empty());
        }
        if (command.next().get() instanceof EventPlacement.VenueDays days) {
            UUID booked = UUID.randomUUID();
            bookVenue(booked, days.venueId(), venueKinds.getOrDefault(days.venueId(), PlaceKind.HOTEL),
                    EventBookingState.CONFIRMED);
            return new ReplaceResult.Replaced(Optional.of(new EventBookingRef.VenueBookingRef(booked)));
        }
        UUID created = UUID.randomUUID();
        book(created, EventBookingState.PENDING);
        return new ReplaceResult.Replaced(Optional.of(new EventBookingRef.RoomBookingRef(created,
                Optional.empty())));
    }

    @Override
    public TransferOutcome transferEventBooking(EventBookingRef ref, UUID newCommunityId) {
        transfers.add(new Transfer(ref, newCommunityId));
        return transferOutcome;
    }

    @Override
    public CancelOutcome cancelEventBooking(EventBookingRef ref, UUID changedBy) {
        cancelled.add(ref);
        return cancelOutcome;
    }

    @Override
    public CancelOutcome cancelEventSeriesBooking(EventBookingRef ref, UUID changedBy) {
        cancelledSeries.add(ref);
        return CancelOutcome.CANCELLED;
    }

    @Override
    public Map<EventBookingRef, EventBookingView> eventBookings(Collection<EventBookingRef> refs) {
        bookingQueries.add(List.copyOf(refs));
        Map<EventBookingRef, EventBookingView> found = new HashMap<>();
        for (EventBookingRef ref : refs) {
            if (ref instanceof EventBookingRef.RoomBookingRef room && views.containsKey(room.bookingRequestId())) {
                found.put(ref, views.get(room.bookingRequestId()));
            }
            if (ref instanceof EventBookingRef.VenueBookingRef venue && views.containsKey(venue.venueBookingId())) {
                found.put(ref, views.get(venue.venueBookingId()));
            }
        }
        return found;
    }

    @Override
    public boolean hasBookingRequestsFor(UUID communityId) {
        return false;
    }

    @Override
    public Optional<BookingRequestState> bookingRequestStatus(UUID bookingRequestId) {
        return Optional.ofNullable(views.get(bookingRequestId))
                .map(view -> BookingRequestState.valueOf(view.state().name()));
    }
}
