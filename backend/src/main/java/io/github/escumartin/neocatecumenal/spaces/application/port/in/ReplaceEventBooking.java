package io.github.escumartin.neocatecumenal.spaces.application.port.in;

import io.github.escumartin.neocatecumenal.spaces.ReplaceEventBookingCommand;
import io.github.escumartin.neocatecumenal.spaces.ReplaceResult;

public interface ReplaceEventBooking {

    ReplaceResult replace(ReplaceEventBookingCommand command);
}
