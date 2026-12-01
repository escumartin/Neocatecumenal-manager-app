package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record MemberUsedDrawView(Instant markedAt, int groupNumber, List<GroupMember> companions) {

    public MemberUsedDrawView {
        Objects.requireNonNull(markedAt);
        companions = List.copyOf(companions);
    }
}
