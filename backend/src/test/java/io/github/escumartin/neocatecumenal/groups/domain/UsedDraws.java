package io.github.escumartin.neocatecumenal.groups.domain;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class UsedDraws {

    public static final UUID COMMUNITY = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    public static final Instant START = Instant.parse("2026-01-01T10:00:00Z");

    private UsedDraws() {
    }

    @SafeVarargs
    public static UsedDraw at(Instant markedAt, List<GroupMember>... groups) {
        return withId(UUID.randomUUID(), markedAt, groups);
    }

    @SafeVarargs
    public static UsedDraw number(int order, List<GroupMember>... groups) {
        return at(START.plusSeconds(order), groups);
    }

    @SafeVarargs
    public static UsedDraw withId(UUID id, Instant markedAt, List<GroupMember>... groups) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        for (int index = 0; index < groups.length; index++) {
            for (GroupMember member : groups[index]) {
                groupOf.put(member.id(), index + 1);
            }
        }
        return new UsedDraw(id, COMMUNITY, groups.length, markedAt, groupOf);
    }

    public static UsedDraw of(UUID id, UUID communityId, Instant markedAt, Map<MemberRef, Integer> groupOf,
            int groupCount) {
        return new UsedDraw(id, communityId, groupCount, markedAt, groupOf);
    }
}
