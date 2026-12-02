package io.github.escumartin.neocatecumenal.spaces.application;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

final class InMemoryVenueBookings implements VenueBookingRepository {

    final Map<VenueBookingId, VenueBooking> stored = new LinkedHashMap<>();

    @Override
    public VenueBooking save(VenueBooking booking) {
        stored.put(booking.id(), copy(booking));
        return booking;
    }

    @Override
    public Optional<VenueBooking> findById(VenueBookingId id) {
        return Optional.ofNullable(stored.get(id)).map(InMemoryVenueBookings::copy);
    }

    @Override
    public List<VenueBooking> findAllById(Collection<VenueBookingId> ids) {
        return ids.stream().map(stored::get).filter(Objects::nonNull).map(InMemoryVenueBookings::copy).toList();
    }

    @Override
    public Optional<VenueBooking> findActiveByEventId(EventId eventId) {
        return stored.values().stream()
                .filter(booking -> booking.eventId().equals(eventId) && booking.status() == VenueBookingStatus.CONFIRMED)
                .findFirst().map(InMemoryVenueBookings::copy);
    }

    @Override
    public List<LocalDate> findConflicts(VenueId venueId, LocalDate firstDate, LocalDate lastDate,
            Optional<EventId> excludedEventId) {
        return firstDate.datesUntil(lastDate.plusDays(1))
                .filter(day -> stored.values().stream()
                        .filter(booking -> booking.venueId().equals(venueId))
                        .filter(booking -> booking.status() == VenueBookingStatus.CONFIRMED)
                        .filter(booking -> excludedEventId.map(excluded -> !excluded.equals(booking.eventId())).orElse(true))
                        .anyMatch(booking -> !day.isBefore(booking.firstDate()) && !day.isAfter(booking.lastDate())))
                .toList();
    }

    @Override
    public boolean existsByCommunity(CommunityId communityId) {
        return stored.values().stream().anyMatch(booking -> booking.communityId().equals(communityId));
    }

    @Override
    public int deleteWithLastDateBefore(LocalDate date) {
        int before = stored.size();
        stored.values().removeIf(booking -> booking.lastDate().isBefore(date));
        return before - stored.size();
    }

    private static VenueBooking copy(VenueBooking booking) {
        return VenueBooking.restore(booking.id(), booking.venueId(), booking.communityId(), booking.eventId(),
                booking.startsAt(), booking.lastDate(), booking.status());
    }
}
