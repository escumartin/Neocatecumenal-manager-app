package io.github.escumartin.neocatecumenal.community;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CommunityRosterTest {

    @Test
    void theRosterKeepsItsOwnCopyOfTheMembers() {
        List<RosterMember> members = new ArrayList<>(List.of(new RosterMember("Ana", Optional.empty())));
        CommunityRoster roster = new CommunityRoster(true, members);

        members.add(new RosterMember("Luis", Optional.empty()));

        assertThat(roster.members()).hasSize(1);
    }
}
