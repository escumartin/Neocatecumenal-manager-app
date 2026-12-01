package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity(name = "UsedDrawRecord")
@Table(name = "groups_used_draw")
class UsedDrawJpaEntity {

    @Id
    UUID id;

    @Column(name = "community_id", nullable = false)
    UUID communityId;

    @Column(name = "group_count", nullable = false)
    short groupCount;

    @Column(name = "marked_at", nullable = false)
    Instant markedAt;

    protected UsedDrawJpaEntity() {
    }
}
