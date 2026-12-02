package io.github.escumartin.neocatecumenal.spaces.application.port.out;

import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import java.time.LocalDate;

public interface VenueBookingCounter {

    int activeFutureBookings(VenueId venueId, LocalDate today);
}
