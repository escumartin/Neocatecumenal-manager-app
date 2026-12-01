package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.Group;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record UsedDrawView(UUID id, Instant markedAt, List<Group> groups) {

    public UsedDrawView {
        Objects.requireNonNull(id);
        Objects.requireNonNull(markedAt);
        groups = List.copyOf(groups);
    }
}
