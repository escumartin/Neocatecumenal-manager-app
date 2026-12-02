package io.github.escumartin.neocatecumenal.spaces.application.port.in;

import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.EventBookingView;
import java.util.Collection;
import java.util.Map;

public interface GetEventBookings {

    Map<EventBookingRef, EventBookingView> get(Collection<EventBookingRef> refs);
}
