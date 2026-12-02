package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "venue")
class VenueEntity {

    @Id
    UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    VenueKind kind;

    @Column(nullable = false, length = 80)
    String name;

    @Column(nullable = false)
    boolean active;

    @Version
    Long version;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    protected VenueEntity() {
    }
}
