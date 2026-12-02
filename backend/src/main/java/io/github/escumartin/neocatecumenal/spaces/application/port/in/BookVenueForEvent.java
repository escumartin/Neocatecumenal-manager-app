package io.github.escumartin.neocatecumenal.spaces.application.port.in;

import io.github.escumartin.neocatecumenal.spaces.VenueBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.VenueBookingResult;

public interface BookVenueForEvent {

    VenueBookingResult bookVenue(VenueBookingCommand command);
}
