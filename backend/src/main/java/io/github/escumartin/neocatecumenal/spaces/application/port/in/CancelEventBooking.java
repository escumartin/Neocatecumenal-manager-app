package io.github.escumartin.neocatecumenal.spaces.application.port.in;

import io.github.escumartin.neocatecumenal.spaces.CancelOutcome;
import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import java.util.UUID;

public interface CancelEventBooking {

    CancelOutcome cancel(EventBookingRef ref, UUID changedBy);

    CancelOutcome cancelSeries(EventBookingRef ref, UUID changedBy);
}
