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

    public static UUID resolveManagedCommunity(Requester requester, Optional<UUID> requested) {
        requireManager(requester);
        return resolveCommunity(requester, requested);
    }

    public static void authorizeManagedResource(Requester requester, UUID resourceCommunityId) {
        requireManager(requester);
        if (requester.role() == RequesterRole.MODERATOR && !requester.communityId().equals(resourceCommunityId)) {
            throw new GroupsDomainException("NOT_FOUND");
        }
    }

    public static void requireWritable(boolean communityActive) {
        if (!communityActive) {
            throw new GroupsDomainException("COMMUNITY_DEACTIVATED");
        }
    }

    public static void requireReadable(Requester requester, boolean communityActive) {
        if (!communityActive && requester.role() != RequesterRole.ADMINISTRATOR) {
            throw new GroupsDomainException("COMMUNITY_DEACTIVATED");
        }
    }

    public static void requireManager(Requester requester) {
        if (requester.role() == RequesterRole.REGISTERED) {
            throw new GroupsDomainException("FORBIDDEN");
        }
    }
}
