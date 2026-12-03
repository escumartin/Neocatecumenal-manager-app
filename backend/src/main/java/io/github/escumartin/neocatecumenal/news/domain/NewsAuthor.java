package io.github.escumartin.neocatecumenal.news.domain;

import java.util.Objects;

public sealed interface NewsAuthor {

    record Parish() implements NewsAuthor {
    }

    record CommunityAuthor(CommunityId community) implements NewsAuthor {

        public CommunityAuthor {
            Objects.requireNonNull(community);
        }
    }
}
