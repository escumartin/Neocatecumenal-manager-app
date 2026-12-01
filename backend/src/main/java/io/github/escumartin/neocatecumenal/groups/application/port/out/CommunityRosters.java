package io.github.escumartin.neocatecumenal.groups.application.port.out;

import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityRosters {

    Optional<Roster> rosterOf(UUID communityId);

    Optional<UUID> communityOfMember(UUID memberId);

    record Roster(boolean active, List<GroupMember> members) {

        public Roster {
            members = List.copyOf(members);
        }
    }
}
