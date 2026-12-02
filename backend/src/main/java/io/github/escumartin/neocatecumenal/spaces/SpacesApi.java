package io.github.escumartin.neocatecumenal.spaces;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface SpacesApi {

    EventBookingResult requestForEvent(EventBookingCommand command);

    EventBookingResult requestSeriesForEvents(EventSeriesBookingCommand command);

    VenueBookingResult bookVenueForEvent(VenueBookingCommand command);

    ReplaceResult replaceEventBooking(ReplaceEventBookingCommand command);

    TransferOutcome transferEventBooking(EventBookingRef ref, UUID newCommunityId);

    CancelOutcome cancelEventBooking(EventBookingRef ref, UUID changedBy);

    CancelOutcome cancelEventSeriesBooking(EventBookingRef ref, UUID changedBy);

    Map<EventBookingRef, EventBookingView> eventBookings(Collection<EventBookingRef> refs);

    Optional<BookingRequestState> bookingRequestStatus(UUID bookingRequestId);

    boolean hasBookingRequestsFor(UUID communityId);

    Optional<PlaceKind> venueKind(UUID venueId);
}
