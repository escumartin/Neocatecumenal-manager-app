package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import java.util.Optional;

public interface GetNews {

    NewsView get(Optional<Actor> actor, NewsId id);
}
