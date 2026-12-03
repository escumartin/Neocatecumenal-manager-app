package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.Actor;
import java.util.Optional;

public interface ListNews {

    NewsSummaryPage list(Optional<Actor> actor, AuthorFilter filter, int page, int size);
}
