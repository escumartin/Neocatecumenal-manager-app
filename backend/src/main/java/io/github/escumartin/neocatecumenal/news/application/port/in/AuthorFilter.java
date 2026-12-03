package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.util.Objects;

public sealed interface AuthorFilter {

    record Any() implements AuthorFilter {
    }

    record ParishOnly() implements AuthorFilter {
    }

    record OfCommunity(CommunityId community) implements AuthorFilter {

        public OfCommunity {
            Objects.requireNonNull(community);
        }
    }
}
