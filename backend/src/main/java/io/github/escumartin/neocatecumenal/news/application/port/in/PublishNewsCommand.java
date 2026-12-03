package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.util.Optional;

public record PublishNewsCommand(Optional<AuthorKind> authorKind, Optional<CommunityId> community, String title,
        String body) {

    public enum AuthorKind {
        PARISH,
        COMMUNITY
    }
}
