package io.github.escumartin.neocatecumenal.agenda.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueKind;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "event")
class EventEntity {

    @Id
    UUID id;

    @Column(name = "community_id", nullable = false)
    UUID communityId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    EventType type;

    @Column(nullable = false, length = 120)
    String title;

    @Column(name = "event_date", nullable = false)
    LocalDate eventDate;

    @Column(name = "end_date")
    LocalDate endDate;

    @Column(name = "start_time")
    LocalTime startTime;

    @Column(name = "end_time")
    LocalTime endTime;

    @Column(name = "room_id")
    UUID roomId;

    @Column(name = "venue_id")
    UUID venueId;

    @Enumerated(EnumType.STRING)
    @Column(name = "venue_kind", length = 16)
    VenueKind venueKind;

    @Column(name = "booking_request_id")
    UUID bookingRequestId;

    @Column(name = "booking_id")
    UUID bookingId;

    @Column(name = "venue_booking_id")
    UUID venueBookingId;

    @Column(name = "series_id")
    UUID seriesId;

    @Column(length = 1000)
    String readings;

    @Column(length = 2000)
    String body;

    @Column(precision = 7, scale = 2)
    BigDecimal price;

    @Column(name = "created_by")
    UUID createdBy;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Version
    Long version;

    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 100)
    @CollectionTable(name = "event_participant", joinColumns = @JoinColumn(name = "event_id"))
    @Column(name = "community_id", nullable = false)
    Set<UUID> participants = new HashSet<>();

    protected EventEntity() {
    }
}
