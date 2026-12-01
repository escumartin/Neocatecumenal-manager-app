package io.github.escumartin.neocatecumenal.groups.domain;

import static io.github.escumartin.neocatecumenal.groups.domain.UsedDraws.number;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class HistoryRetentionTest {

    private final GroupMember a = GroupMembers.member("A");
    private final GroupMember b = GroupMembers.member("B");
    private final GroupMember c = GroupMembers.member("C");
    private final GroupMember d = GroupMembers.member("D");

    private static List<GroupMember> group(GroupMember... members) {
        return List.of(members);
    }

    private static List<UUID> ids(UsedDraw... draws) {
        return List.of(draws).stream().map(UsedDraw::id).toList();
    }

    @Test
    void completedCyclesDoNotPurgeAnythingBelowTheCap() {
        UsedDraw first = number(1, group(a, b), group(c, d));
        UsedDraw second = number(2, group(a, c), group(b, d));
        UsedDraw third = number(3, group(a, d), group(b, c));
        UsedDraw fourth = number(4, group(a, b), group(c, d));

        assertThat(HistoryRetention.toPurge(List.of(first, second, third, fourth), List.of(a, b, c, d))).isEmpty();
    }

    @Test
    void purgingBelowTheCapKeepsEveryRepeatedPairOfTheReplay() {
        GroupMember e = GroupMembers.member("E");
        List<GroupMember> roster = List.of(a, b, c, d, e);
        List<UsedDraw> draws = List.of(number(1, group(a, b, c), group(d, e)), number(2, group(a, d, e), group(b, c)),
                number(3, group(b, d, e), group(a, c)), number(4, group(c, d, e), group(a, b)));
        CompanionHistory before = CompanionHistory.replay(draws, roster);

        Set<UUID> purged = HistoryRetention.toPurge(draws, roster);
        List<UsedDraw> kept = draws.stream().filter(draw -> !purged.contains(draw.id())).toList();
        CompanionHistory after = CompanionHistory.replay(kept, roster);

        assertThat(purged).isEmpty();
        for (GroupMember first : roster) {
            for (GroupMember second : roster) {
                if (first != second) {
                    assertThat(after.repeated(first.id(), second.id()))
                            .isEqualTo(before.repeated(first.id(), second.id()));
                }
            }
        }
        assertThat(after.repeated(d.id(), e.id())).isFalse();
    }

    @Test
    void theMostRecentDrawIsNeverPurgedByTheCap() {
        List<GroupMember> roster = twentyMembers();
        List<UsedDraw> draws = sameDrawRepeated(roster, 75);

        assertThat(HistoryRetention.toPurge(draws, roster)).doesNotContain(draws.get(74).id());
    }

    @Test
    void purgingTwiceLeavesNothingMoreToPurge() {
        List<GroupMember> roster = twentyMembers();
        List<UsedDraw> draws = sameDrawRepeated(roster, 70);

        Set<UUID> purged = HistoryRetention.toPurge(draws, roster);
        List<UsedDraw> kept = draws.stream().filter(draw -> !purged.contains(draw.id())).toList();

        assertThat(purged).hasSize(10);
        assertThat(HistoryRetention.toPurge(kept, roster)).isEmpty();
    }

    @Test
    void drawsWithFewerThanTwoCurrentMembersArePurged() {
        GroupMember gone = GroupMembers.member("Gone");
        GroupMember alsoGone = GroupMembers.member("AlsoGone");
        UsedDraw undersized = number(1, group(a, gone), group(alsoGone));
        UsedDraw kept = number(2, group(a, b), group(c, d));

        assertThat(HistoryRetention.toPurge(List.of(undersized, kept), List.of(a, b, c, d)))
                .containsExactlyInAnyOrderElementsOf(ids(undersized));
    }

    @Test
    void thereIsNoExpiryByTime() {
        UsedDraw old = UsedDraws.at(Instant.parse("2019-01-01T00:00:00Z"), group(a, b), group(c, d));
        UsedDraw recent = UsedDraws.at(Instant.parse("2026-11-01T00:00:00Z"), group(a, c), group(b, d));

        assertThat(HistoryRetention.toPurge(List.of(old, recent), List.of(a, b, c, d))).isEmpty();
    }

    private static List<GroupMember> twentyMembers() {
        return IntStream.range(0, 20).mapToObj(index -> GroupMembers.member("Member" + index)).toList();
    }

    private static List<UsedDraw> sameDrawRepeated(List<GroupMember> roster, int times) {
        List<UsedDraw> draws = new ArrayList<>();
        for (int order = 1; order <= times; order++) {
            draws.add(number(order, group(roster.get(0), roster.get(1)), roster.subList(2, roster.size())));
        }
        return draws;
    }

    @Test
    void sixtyDrawsAreKeptInFull() {
        List<GroupMember> roster = twentyMembers();

        assertThat(HistoryRetention.toPurge(sameDrawRepeated(roster, 60), roster)).isEmpty();
    }

    @Test
    void theSixtyFirstDrawPurgesTheOldest() {
        List<GroupMember> roster = twentyMembers();
        List<UsedDraw> draws = sameDrawRepeated(roster, 61);

        assertThat(HistoryRetention.toPurge(draws, roster)).containsExactly(draws.get(0).id());
    }

    @Test
    void theCapKeepsTheSixtyMostRecentWhateverTheListOrder() {
        List<GroupMember> roster = twentyMembers();
        List<UsedDraw> draws = new ArrayList<>(sameDrawRepeated(roster, 63));
        List<UUID> oldest = ids(draws.get(0), draws.get(1), draws.get(2));
        Collections.reverse(draws);

        assertThat(HistoryRetention.toPurge(draws, roster)).containsExactlyInAnyOrderElementsOf(oldest);
    }

    @Test
    void asManyCouplesAsGroupsNeverCompleteACycleSoOnlyTheCapPurges() {
        List<GroupMember> couple1 = GroupMembers.couple("A1", "A2");
        List<GroupMember> couple2 = GroupMembers.couple("B1", "B2");
        List<GroupMember> couple3 = GroupMembers.couple("C1", "C2");
        List<GroupMember> roster = new ArrayList<>(couple1);
        roster.addAll(couple2);
        roster.addAll(couple3);
        List<UsedDraw> draws = new ArrayList<>();
        for (int order = 1; order <= 65; order++) {
            draws.add(number(order, couple1, couple2, couple3));
        }

        assertThat(HistoryRetention.toPurge(draws, roster))
                .containsExactlyInAnyOrderElementsOf(draws.subList(0, 5).stream().map(UsedDraw::id).toList());
    }
}
