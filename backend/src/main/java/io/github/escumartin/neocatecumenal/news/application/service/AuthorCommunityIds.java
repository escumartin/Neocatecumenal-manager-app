package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.spi.LoggingEventBuilder;

final class AuthorCommunityIds {

    private AuthorCommunityIds() {
    }

    static Optional<UUID> of(NewsAuthor author) {
        return switch (author) {
            case NewsAuthor.Parish parish -> Optional.empty();
            case NewsAuthor.CommunityAuthor community -> Optional.of(community.community().value());
        };
    }

    static LoggingEventBuilder describe(LoggingEventBuilder event, NewsAuthor author) {
        Optional<UUID> community = of(author);
        LoggingEventBuilder described = event.addKeyValue("authorKind", community.isPresent() ? "COMMUNITY" : "PARISH");
        return community.map(id -> described.addKeyValue("authorCommunityId", id)).orElse(described);
    }
}
