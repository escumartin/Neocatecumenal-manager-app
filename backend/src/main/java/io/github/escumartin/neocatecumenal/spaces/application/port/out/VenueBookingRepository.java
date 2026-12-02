package io.github.escumartin.neocatecumenal.spaces.application.port.out;

import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VenueBookingRepository {

    VenueBooking save(VenueBooking booking);

    Optional<VenueBooking> findById(VenueBookingId id);

    List<VenueBooking> findAllById(Collection<VenueBookingId> ids);

    Optional<VenueBooking> findActiveByEventId(EventId eventId);

    List<LocalDate> findConflicts(VenueId venueId, LocalDate firstDate, LocalDate lastDate,
            Optional<EventId> excludedEventId);

    boolean existsByCommunity(CommunityId communityId);

    int deleteWithLastDateBefore(LocalDate date);
}
