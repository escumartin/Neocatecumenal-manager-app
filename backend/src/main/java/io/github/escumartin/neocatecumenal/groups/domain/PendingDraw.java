package io.github.escumartin.neocatecumenal.groups.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record PendingDraw(UUID drawId, UUID communityId, Instant issuedAt, int groupCount,
        Map<MemberRef, Integer> groupOf) {

    public PendingDraw {
        Objects.requireNonNull(drawId);
        Objects.requireNonNull(communityId);
        Objects.requireNonNull(issuedAt);
        groupOf = Map.copyOf(groupOf);
        if (groupCount < GroupCount.MIN || groupCount > GroupCount.MAX
                || groupOf.values().stream().anyMatch(group -> group < 1 || group > groupCount)) {
            throw new GroupsDomainException("INVALID_PENDING_DRAW");
        }
    }
}
