package io.github.escumartin.neocatecumenal.news.domain;

import java.time.Instant;
import java.util.UUID;

final class NewsFixtures {

    static final Instant PUBLISHED_AT = Instant.parse("2026-03-10T09:00:00Z");
    static final CommunityId COMMUNITY_ONE = new CommunityId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    static final CommunityId COMMUNITY_TWO = new CommunityId(UUID.fromString("00000000-0000-0000-0000-000000000002"));

    private NewsFixtures() {
    }

    static News newsBy(NewsAuthor author) {
        return News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle("Aviso"), new NewsBody("Texto"),
                PUBLISHED_AT);
    }
}
