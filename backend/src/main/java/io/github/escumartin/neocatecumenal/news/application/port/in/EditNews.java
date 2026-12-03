package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.Actor;

public interface EditNews {

    NewsView edit(Actor actor, EditNewsCommand command);
}
