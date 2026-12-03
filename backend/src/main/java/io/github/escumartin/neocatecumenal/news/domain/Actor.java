package io.github.escumartin.neocatecumenal.news.domain;

import java.util.Objects;

public record Actor(ActorRole role, CommunityId community) {

    public Actor {
        Objects.requireNonNull(role);
        Objects.requireNonNull(community);
    }
}
