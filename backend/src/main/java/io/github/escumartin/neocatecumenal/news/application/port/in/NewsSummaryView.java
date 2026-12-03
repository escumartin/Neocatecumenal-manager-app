package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import java.time.Instant;
import java.util.Optional;

public record NewsSummaryView(NewsId id, AuthorLabel authorLabel, String title, String excerpt,
        Instant publishedAt, Optional<Instant> editedAt, boolean canManage) {
}
