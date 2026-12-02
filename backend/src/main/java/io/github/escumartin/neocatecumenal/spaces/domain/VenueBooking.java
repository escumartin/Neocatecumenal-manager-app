package io.github.escumartin.neocatecumenal.spaces.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

public final class VenueBooking {

    private final VenueBookingId id;
    private final VenueId venueId;
    private CommunityId communityId;
    private final EventId eventId;
    private final LocalDateTime startsAt;
    private final LocalDate lastDate;
    private VenueBookingStatus status;

    private VenueBooking(VenueBookingId id, VenueId venueId, CommunityId communityId, EventId eventId,
            LocalDateTime startsAt, LocalDate lastDate, VenueBookingStatus status) {
        this.id = Objects.requireNonNull(id);
        this.venueId = Objects.requireNonNull(venueId);
        this.communityId = Objects.requireNonNull(communityId);
        this.eventId = Objects.requireNonNull(eventId);
        this.startsAt = Objects.requireNonNull(startsAt);
        this.lastDate = Objects.requireNonNull(lastDate);
        this.status = Objects.requireNonNull(status);
        if (lastDate.isBefore(startsAt.toLocalDate())) {
            throw new SpacesFieldInvalid("endDate", "END_NOT_AFTER_START");
        }
    }

    public static VenueBooking confirm(Venue venue, CommunityId communityId, EventId eventId, LocalDateTime startsAt,
            LocalDate lastDate, LocalDateTime now) {
        venue.requireActive();
        if (!startsAt.isAfter(now)) {
            throw new SpacesFieldInvalid("date", "START_NOT_IN_FUTURE");
        }
        return new VenueBooking(new VenueBookingId(UUID.randomUUID()), venue.id(), communityId, eventId, startsAt,
                lastDate, VenueBookingStatus.CONFIRMED);
    }

    public static VenueBooking restore(VenueBookingId id, VenueId venueId, CommunityId communityId, EventId eventId,
            LocalDateTime startsAt, LocalDate lastDate, VenueBookingStatus status) {
        return new VenueBooking(id, venueId, communityId, eventId, startsAt, lastDate, status);
    }

    public void cancel(LocalDateTime now) {
        if (status != VenueBookingStatus.CONFIRMED) {
            throw new BookingRequestNotActive();
        }
        if (hasStarted(now)) {
            throw new BookingAlreadyStarted();
        }
        status = VenueBookingStatus.CANCELLED;
    }

    public void transferTo(CommunityId newCommunityId, LocalDateTime now) {
        if (hasStarted(now)) {
            throw new BookingAlreadyStarted();
        }
        this.communityId = Objects.requireNonNull(newCommunityId);
    }

    public boolean hasStarted(LocalDateTime now) {
        return !startsAt.isAfter(now);
    }

    public boolean overlaps(VenueBooking other) {
        return !firstDate().isAfter(other.lastDate) && !other.firstDate().isAfter(lastDate);
    }

    public VenueBookingId id() {
        return id;
    }

    public VenueId venueId() {
        return venueId;
    }

    public CommunityId communityId() {
        return communityId;
    }

    public EventId eventId() {
        return eventId;
    }

    public LocalDateTime startsAt() {
        return startsAt;
    }

    public LocalDate firstDate() {
        return startsAt.toLocalDate();
    }

    public LocalDate lastDate() {
        return lastDate;
    }

    public VenueBookingStatus status() {
        return status;
    }
}
