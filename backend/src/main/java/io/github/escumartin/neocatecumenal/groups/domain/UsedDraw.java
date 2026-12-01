package io.github.escumartin.neocatecumenal.groups.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record UsedDraw(UUID id, UUID communityId, int groupCount, Instant markedAt, Map<MemberRef, Integer> groupOf) {

    public UsedDraw {
        Objects.requireNonNull(id);
        Objects.requireNonNull(communityId);
        Objects.requireNonNull(markedAt);
        groupOf = Map.copyOf(groupOf);
        if (groupCount < GroupCount.MIN || groupCount > GroupCount.MAX || groupOf.size() < 2
                || groupOf.values().stream().anyMatch(group -> group < 1 || group > groupCount)) {
            throw new GroupsDomainException("INVALID_USED_DRAW");
        }
    }
}
