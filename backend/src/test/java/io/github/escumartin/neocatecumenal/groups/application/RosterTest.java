package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RosterTest {

    @Test
    void theRosterKeepsItsOwnCopyOfTheMembers() {
        List<GroupMember> members = new ArrayList<>(List.of(GroupMembers.member("Ana")));
        Roster roster = new Roster(true, members);

        members.add(GroupMembers.member("Luis"));

        assertThat(roster.members()).hasSize(1);
    }
}
