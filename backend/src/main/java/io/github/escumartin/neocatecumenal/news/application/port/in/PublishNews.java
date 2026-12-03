package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.Actor;

public interface PublishNews {

    NewsView publish(Actor actor, PublishNewsCommand command);
}
