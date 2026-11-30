package io.github.escumartin.neocatecumenal.community;

import java.util.List;

public record CommunityRoster(boolean active, List<RosterMember> members) {

    public CommunityRoster {
        members = List.copyOf(members);
    }
}
