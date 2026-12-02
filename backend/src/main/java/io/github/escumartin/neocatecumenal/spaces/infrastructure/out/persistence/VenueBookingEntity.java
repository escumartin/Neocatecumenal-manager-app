package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "venue_booking")
class VenueBookingEntity {

    @Id
    UUID id;

    @Column(name = "venue_id", nullable = false)
    UUID venueId;

    @Column(name = "community_id", nullable = false)
    UUID communityId;

    @Column(name = "event_id", nullable = false)
    UUID eventId;

    @Column(name = "first_date", nullable = false)
    LocalDate firstDate;

    @Column(name = "starts_at")
    LocalDateTime startsAt;

    @Column(name = "last_date", nullable = false)
    LocalDate lastDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    VenueBookingStatus status;

    @Version
    Long version;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    protected VenueBookingEntity() {
    }
}
