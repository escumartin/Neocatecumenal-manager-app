package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;

public interface DeleteNews {

    void delete(Actor actor, NewsId id);
}
