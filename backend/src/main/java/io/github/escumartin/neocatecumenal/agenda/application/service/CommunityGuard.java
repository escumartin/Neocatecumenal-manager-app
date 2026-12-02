package io.github.escumartin.neocatecumenal.agenda.application.service;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;

final class CommunityGuard {

    private static final String COMMUNITY = "communityId";
    private static final String PARTICIPANTS = "participantCommunityIds";

    private final CommunityDirectory communities;

    CommunityGuard(CommunityDirectory communities) {
        this.communities = communities;
    }

    void lockForShare(CommunityId acting, Set<CommunityId> participants) {
        Stream.concat(Stream.of(acting), participants.stream()).distinct()
                .sorted(Comparator.comparing(community -> community.value().toString()))
                .forEach(community -> {
                    if (!communities.lockForShare(community)) {
                        throw new AgendaFieldInvalid(community.equals(acting) ? COMMUNITY : PARTICIPANTS,
                                "COMMUNITY_NOT_FOUND");
                    }
                });
    }

    void requireActive(CommunityId community) {
        CommunityInfo info = communities.find(community)
                .orElseThrow(() -> new AgendaFieldInvalid(COMMUNITY, "COMMUNITY_NOT_FOUND"));
        if (!info.active()) {
            throw new AgendaFieldInvalid(COMMUNITY, "COMMUNITY_DEACTIVATED");
        }
    }
}
