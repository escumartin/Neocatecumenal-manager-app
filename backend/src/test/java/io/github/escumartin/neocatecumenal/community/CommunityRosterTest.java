package io.github.escumartin.neocatecumenal.community;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CommunityRosterTest {

    @Test
    void theRosterKeepsItsOwnCopyOfTheMembers() {
        List<RosterMember> members = new ArrayList<>(List.of(new RosterMember(UUID.randomUUID(), "Ana", Optional.empty(), Optional.empty())));
        CommunityRoster roster = new CommunityRoster(true, members);

        members.add(new RosterMember(UUID.randomUUID(), "Luis", Optional.empty(), Optional.empty()));

        assertThat(roster.members()).hasSize(1);
    }
}
