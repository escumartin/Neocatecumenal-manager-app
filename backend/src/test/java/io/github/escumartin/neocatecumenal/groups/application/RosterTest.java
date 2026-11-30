package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RosterTest {

    @Test
    void theRosterKeepsItsOwnCopyOfTheMembers() {
        List<GroupMember> members = new ArrayList<>(List.of(new GroupMember("Ana", Optional.empty())));
        Roster roster = new Roster(true, members);

        members.add(new GroupMember("Luis", Optional.empty()));

        assertThat(roster.members()).hasSize(1);
    }
}
