package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueBooked;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult.VenueUnavailable;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.BookVenueForEvent;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKindNotAllowed;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class BookVenueForEventService implements BookVenueForEvent {

    private static final Logger log = LoggerFactory.getLogger(BookVenueForEventService.class);

    private final VenueRepository venues;
    private final VenueBookingRepository bookings;
    private final Clock clock;

    public BookVenueForEventService(VenueRepository venues, VenueBookingRepository bookings, Clock clock) {
        this.venues = venues;
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public VenueBookingResult bookVenue(VenueBookingCommand command) {
        Optional<Venue> found = venues.findByIdForBooking(new VenueId(command.venueId()));
        if (found.isEmpty()) {
            return new VenueUnavailable(VenueUnavailable.Reason.NOT_FOUND);
        }
        Venue venue = found.get();
        if (!venue.active()) {
            return new VenueUnavailable(VenueUnavailable.Reason.INACTIVE);
        }
        try {
            venue.requireKindIn(VenueKinds.of(command.allowedKinds()));
        } catch (VenueKindNotAllowed notAllowed) {
            return new VenueUnavailable(VenueUnavailable.Reason.KIND_NOT_ALLOWED);
        }
        LocalDate first = command.firstDate();
        LocalDate last = command.lastDate();
        VenueBooking booking = VenueBooking.confirm(venue, new CommunityId(command.communityId()),
                new EventId(command.eventId()), command.startsAt(), last, LocalDateTime.now(clock));
        List<LocalDate> conflicts = bookings.findConflicts(venue.id(), first, last, Optional.empty());
        if (!conflicts.isEmpty()) {
            return new VenueOccupied(conflicts);
        }
        VenueBooking saved = bookings.save(booking);
        log.atInfo().addKeyValue("venueBookingId", saved.id().value())
                .log("Reserva de lugar confirmada para un evento");
        return new VenueBooked(saved.id().value());
    }
}
