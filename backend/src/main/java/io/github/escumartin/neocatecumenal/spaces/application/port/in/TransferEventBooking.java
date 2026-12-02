package io.github.escumartin.neocatecumenal.spaces.application.port.in;

import io.github.escumartin.neocatecumenal.spaces.EventBookingRef;
import io.github.escumartin.neocatecumenal.spaces.TransferOutcome;
import java.util.UUID;

public interface TransferEventBooking {

    TransferOutcome transfer(EventBookingRef ref, UUID newCommunityId);
}
