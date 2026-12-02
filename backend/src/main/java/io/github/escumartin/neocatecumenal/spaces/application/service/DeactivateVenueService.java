package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.application.port.in.DeactivateVenue;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingCounter;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomPolicy;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNotFound;
import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class DeactivateVenueService implements DeactivateVenue {

    private static final Logger log = LoggerFactory.getLogger(DeactivateVenueService.class);

    private final VenueRepository venues;
    private final VenueBookingCounter bookings;
    private final Clock clock;

    public DeactivateVenueService(VenueRepository venues, VenueBookingCounter bookings, Clock clock) {
        this.venues = venues;
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void deactivate(Actor actor, VenueId venueId) {
        RoomPolicy.requireAdministrator(actor);
        Venue venue = venues.findByIdForUpdate(venueId).orElseThrow(VenueNotFound::new);
        int activeFutureBookings = bookings.activeFutureBookings(venueId, LocalDate.now(clock));
        venue.deactivate(actor, activeFutureBookings);
        venues.save(venue);
        log.atInfo().addKeyValue("venueId", venueId.value()).log("Lugar dado de baja");
    }
}
