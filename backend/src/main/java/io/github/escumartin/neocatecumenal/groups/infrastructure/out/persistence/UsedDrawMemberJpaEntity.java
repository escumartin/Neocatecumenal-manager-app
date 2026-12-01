package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity(name = "UsedDrawMemberRecord")
@Table(name = "groups_used_draw_member")
class UsedDrawMemberJpaEntity {

    @EmbeddedId
    UsedDrawMemberKey key;

    @Column(name = "group_number", nullable = false)
    short groupNumber;

    protected UsedDrawMemberJpaEntity() {
    }
}
