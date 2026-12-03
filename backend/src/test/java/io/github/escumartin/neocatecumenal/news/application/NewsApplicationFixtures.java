package io.github.escumartin.neocatecumenal.news.application;

import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

final class NewsApplicationFixtures {

    static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("UTC"));
    static final CommunityId ONE = new CommunityId(UUID.fromString("00000000-0000-0000-0000-000000000011"));
    static final CommunityId TWO = new CommunityId(UUID.fromString("00000000-0000-0000-0000-000000000022"));
    static final CommunityId DEACTIVATED = new CommunityId(UUID.fromString("00000000-0000-0000-0000-000000000033"));
    static final CommunityId UNKNOWN = new CommunityId(UUID.fromString("00000000-0000-0000-0000-000000000044"));
    static final Actor MODERATOR_ONE = new Actor(ActorRole.MODERATOR, ONE);
    static final Actor MODERATOR_TWO = new Actor(ActorRole.MODERATOR, TWO);
    static final Actor REGISTERED_ONE = new Actor(ActorRole.REGISTERED, ONE);
    static final Actor ADMINISTRATOR = new Actor(ActorRole.ADMINISTRATOR, ONE);

    private NewsApplicationFixtures() {
    }

    static FakeCommunityDirectory directory(List<String> trace) {
        FakeCommunityDirectory directory = new FakeCommunityDirectory(trace);
        directory.add(ONE, 1);
        directory.add(TWO, 7);
        directory.addDeactivated(DEACTIVATED, 9);
        return directory;
    }
}
