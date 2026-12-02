package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.RoomBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef.VenueBookingRef;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.CancelEventBooking;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingAlreadyStarted;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequest;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestNotActive;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestNotFound;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class CancelEventBookingService implements CancelEventBooking {

    private static final Logger log = LoggerFactory.getLogger(CancelEventBookingService.class);

    private final BookingRequestRepository requests;
    private final VenueBookingRepository venueBookings;
    private final Clock clock;

    public CancelEventBookingService(BookingRequestRepository requests, VenueBookingRepository venueBookings,
            Clock clock) {
        this.requests = requests;
        this.venueBookings = venueBookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CancelOutcome cancel(EventBookingRef ref, UUID changedBy) {
        return switch (ref) {
            case RoomBookingRef room -> cancelRoom(room, changedBy, room.bookingId().isPresent());
            case VenueBookingRef venue -> cancelVenue(venue);
        };
    }

    @Override
    @Transactional
    public CancelOutcome cancelSeries(EventBookingRef ref, UUID changedBy) {
        return switch (ref) {
            case RoomBookingRef room -> cancelRoomFromOccurrence(room, changedBy);
            case VenueBookingRef venue -> cancelVenue(venue);
        };
    }

    private CancelOutcome cancelRoomFromOccurrence(RoomBookingRef ref, UUID changedBy) {
        if (ref.bookingId().isEmpty()) {
            return cancelRoom(ref, changedBy, false);
        }
        return requests.findById(new BookingRequestId(ref.bookingRequestId())).map(request -> {
            LocalDateTime now = LocalDateTime.now(clock);
            return attempt(request, () -> request.cancelFromBookingOnBehalfOfEvent(new UserId(changedBy),
                    new BookingId(ref.bookingId().orElseThrow()), now, clock.instant()));
        }).orElse(CancelOutcome.NOT_ACTIVE);
    }

    private CancelOutcome cancelRoom(RoomBookingRef ref, UUID changedBy, boolean singleOccurrence) {
        return requests.findById(new BookingRequestId(ref.bookingRequestId())).map(request -> {
            LocalDateTime now = LocalDateTime.now(clock);
            UserId user = new UserId(changedBy);
            return attempt(request, () -> {
                if (singleOccurrence) {
                    request.cancelBookingOnBehalfOfEvent(user, new BookingId(ref.bookingId().orElseThrow()), now,
                            clock.instant());
                } else {
                    request.cancelOnBehalfOfEvent(user, now, clock.instant());
                }
            });
        }).orElse(CancelOutcome.NOT_ACTIVE);
    }

    private CancelOutcome attempt(BookingRequest request, Runnable cancellation) {
        try {
            cancellation.run();
        } catch (BookingAlreadyStarted started) {
            return CancelOutcome.ALREADY_STARTED;
        } catch (BookingRequestNotActive | BookingRequestNotFound inactive) {
            return CancelOutcome.NOT_ACTIVE;
        }
        requests.save(request);
        log.atInfo().addKeyValue("bookingRequestId", request.id().value())
                .log("Solicitud de salón cancelada por su evento");
        return CancelOutcome.CANCELLED;
    }

    private CancelOutcome cancelVenue(VenueBookingRef ref) {
        return venueBookings.findById(new VenueBookingId(ref.venueBookingId())).map(booking -> {
            try {
                booking.cancel(LocalDateTime.now(clock));
            } catch (BookingAlreadyStarted started) {
                return CancelOutcome.ALREADY_STARTED;
            } catch (BookingRequestNotActive inactive) {
                return CancelOutcome.NOT_ACTIVE;
            }
            VenueBooking saved = venueBookings.save(booking);
            log.atInfo().addKeyValue("venueBookingId", saved.id().value())
                    .log("Reserva de lugar cancelada por su evento");
            return CancelOutcome.CANCELLED;
        }).orElse(CancelOutcome.NOT_ACTIVE);
    }
}
