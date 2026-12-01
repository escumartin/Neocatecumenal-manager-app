package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UnitTest {

    @Test
    void aRosterWithoutMarriagesIsAllSingles() {
        List<GroupMember> roster = List.of(GroupMembers.member("Ana"), GroupMembers.member("Luis"));

        List<Unit> units = Unit.fromRoster(roster);

        assertThat(units).containsExactly(new Unit.Single(roster.get(0)), new Unit.Single(roster.get(1)));
    }

    @Test
    void reciprocalSpousesFormOneCoupleAtThePositionOfTheFirst() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");
        GroupMember single = GroupMembers.member("Eva");
        List<GroupMember> roster = List.of(couple.get(0), single, couple.get(1));

        List<Unit> units = Unit.fromRoster(roster);

        assertThat(units).containsExactly(new Unit.Couple(couple.get(0), couple.get(1)), new Unit.Single(single));
    }

    @Test
    void aSpouseThatPointsBackToNobodyIsASingle() {
        GroupMember target = GroupMembers.member("Luis");
        GroupMember ana = new GroupMember(new MemberRef(UUID.randomUUID()), "Ana", Optional.empty(),
                Optional.of(target.id()));

        assertThat(Unit.fromRoster(List.of(ana, target))).containsExactly(new Unit.Single(ana),
                new Unit.Single(target));
    }

    @Test
    void aSpouseOutsideTheRosterIsASingle() {
        GroupMember ana = new GroupMember(new MemberRef(UUID.randomUUID()), "Ana", Optional.empty(),
                Optional.of(new MemberRef(UUID.randomUUID())));

        assertThat(Unit.fromRoster(List.of(ana))).containsExactly(new Unit.Single(ana));
    }

    @Test
    void everyMemberAppearsInExactlyOneUnit() {
        List<GroupMember> roster = new ArrayList<>(GroupMembers.couple("A", "B"));
        roster.addAll(GroupMembers.couple("C", "D"));
        roster.add(GroupMembers.member("E"));

        List<Unit> units = Unit.fromRoster(roster);

        assertThat(units.stream().flatMap(unit -> unit.members().stream())).containsExactlyInAnyOrderElementsOf(roster);
        assertThat(units).hasSize(3);
    }

    @Test
    void aCoupleKnowsItsSize() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");

        assertThat(new Unit.Couple(couple.get(0), couple.get(1)).members()).hasSize(2);
        assertThat(new Unit.Single(couple.get(0)).members()).hasSize(1);
    }
}
