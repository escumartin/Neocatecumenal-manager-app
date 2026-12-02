package io.github.escumartin.neocatecumenal.spaces.application.service;

import io.github.escumartin.neocatecumenal.spaces.application.port.in.PurgeExpiredVenueBookings;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class PurgeExpiredVenueBookingsService implements PurgeExpiredVenueBookings {

    private static final Logger log = LoggerFactory.getLogger(PurgeExpiredVenueBookingsService.class);

    private final VenueBookingRepository bookings;
    private final Clock clock;

    public PurgeExpiredVenueBookingsService(VenueBookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void purge() {
        int deleted = bookings.deleteWithLastDateBefore(LocalDate.now(clock).minusYears(1));
        if (deleted > 0) {
            log.atInfo().addKeyValue("bookings", deleted).log("Reservas de lugares caducadas eliminadas");
        }
    }
}
