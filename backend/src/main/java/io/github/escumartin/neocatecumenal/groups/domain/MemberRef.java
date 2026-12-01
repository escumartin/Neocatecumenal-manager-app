package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Objects;
import java.util.UUID;

public record MemberRef(UUID value) {

    public MemberRef {
        Objects.requireNonNull(value);
    }
}
