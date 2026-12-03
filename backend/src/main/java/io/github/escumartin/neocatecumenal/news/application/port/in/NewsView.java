package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import java.time.Instant;
import java.util.Optional;

public record NewsView(NewsId id, AuthorLabel authorLabel, String title, String body, Instant publishedAt,
        Optional<Instant> editedAt, long version, boolean canManage) {
}
