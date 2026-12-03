package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.NewsId;

public record EditNewsCommand(NewsId id, long expectedVersion, String title, String body) {
}
