package io.github.escumartin.neocatecumenal.news.domain;

import java.util.Objects;
import java.util.UUID;

public record CommunityId(UUID value) {

    public CommunityId {
        Objects.requireNonNull(value);
    }
}
