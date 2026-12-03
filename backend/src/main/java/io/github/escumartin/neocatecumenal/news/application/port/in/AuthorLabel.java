package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.CommunityId;

public sealed interface AuthorLabel {

    record Parish() implements AuthorLabel {
    }

    record CommunityNumber(CommunityId community, int number) implements AuthorLabel {
    }
}
