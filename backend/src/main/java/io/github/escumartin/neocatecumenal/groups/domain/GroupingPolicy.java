package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Optional;
import java.util.UUID;

public final class GroupingPolicy {

    private GroupingPolicy() {
    }

    public static UUID resolveCommunity(Requester requester, Optional<UUID> requested) {
        if (requester.role() == RequesterRole.ADMINISTRATOR) {
            return requested.orElseThrow(() -> new GroupsFieldInvalid("communityId", "REQUIRED"));
        }
        if (requested.isPresent() && !requested.get().equals(requester.communityId())) {
            throw new GroupsDomainException("FORBIDDEN");
        }
        return requester.communityId();
    }
}
