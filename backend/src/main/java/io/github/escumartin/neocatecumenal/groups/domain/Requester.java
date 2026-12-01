package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Objects;
import java.util.UUID;

public record Requester(UUID userId, RequesterRole role, UUID communityId) {

    public Requester {
        Objects.requireNonNull(userId);
        Objects.requireNonNull(role);
        Objects.requireNonNull(communityId);
    }
}
