package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Objects;
import java.util.UUID;

public record Requester(RequesterRole role, UUID communityId) {

    public Requester {
        Objects.requireNonNull(role);
        Objects.requireNonNull(communityId);
    }
}
