package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

@Embeddable
record UsedDrawMemberKey(@Column(name = "used_draw_id") UUID usedDrawId, @Column(name = "member_id") UUID memberId) {
}
