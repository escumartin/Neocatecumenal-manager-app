package io.github.escumartin.neocatecumenal.groups.domain;

import static io.github.escumartin.neocatecumenal.groups.domain.UsedDraws.number;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CompanionHistoryTest {

    private final GroupMember a = GroupMembers.member("A");
    private final GroupMember b = GroupMembers.member("B");
    private final GroupMember c = GroupMembers.member("C");
    private final GroupMember d = GroupMembers.member("D");

    private static List<GroupMember> group(GroupMember... members) {
        return List.of(members);
    }

    private static GroupMember marriedTo(GroupMember member, GroupMember spouse) {
        return new GroupMember(member.id(), member.givenName(), member.surnames(), Optional.of(spouse.id()));
    }

    @Test
    void anEmptyHistoryHasNoWeightsAndEveryCycleStartsAtZero() {
        CompanionHistory history = CompanionHistory.replay(List.of(), List.of(a, b, c, d));

        assertThat(history.hasWeights()).isFalse();
        assertThat(history.repeated(a.id(), b.id())).isFalse();
        assertThat(history.lastPosition(a.id(), b.id())).isZero();
        assertThat(history.cycleStart(a.id())).isZero();
    }

    @Test
    void aMemberWhoHasNotMetEveryoneKeepsTheCycleOpen() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c, d)), number(2, group(a, c), group(b, d)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c, d));

        assertThat(history.hasWeights()).isTrue();
        assertThat(history.cycleStart(a.id())).isZero();
        assertThat(history.repeated(a.id(), b.id())).isTrue();
        assertThat(history.repeated(a.id(), d.id())).isFalse();
    }

    @Test
    void theCycleRestartsAfterMeetingEveryoneAndThatDrawDoesNotCountInTheNewCycle() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c, d)), number(2, group(a, c), group(b, d)),
                number(3, group(a, d), group(b, c)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c, d));

        assertThat(List.of(a, b, c, d)).allSatisfy(member -> assertThat(history.cycleStart(member.id())).isEqualTo(3));
        assertThat(history.repeated(a.id(), b.id())).isFalse();
        assertThat(history.hasWeights()).isTrue();
        assertThat(history.lastPosition(a.id(), b.id())).isEqualTo(1);
        assertThat(history.lastPosition(a.id(), c.id())).isEqualTo(2);
        assertThat(history.lastPosition(a.id(), d.id())).isEqualTo(3);
    }

    @Test
    void aMeetingAfterTheRestartCountsAsRepeated() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c, d)), number(2, group(a, c), group(b, d)),
                number(3, group(a, d), group(b, c)), number(4, group(a, b), group(c, d)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c, d));

        assertThat(history.repeated(a.id(), b.id())).isTrue();
        assertThat(history.repeated(a.id(), c.id())).isFalse();
        assertThat(history.lastPosition(a.id(), b.id())).isEqualTo(4);
    }

    @Test
    void removingTheOnlyMemberWhoWasMissingCompletesTheCycle() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c, d)), number(2, group(a, c), group(b, d)));

        CompanionHistory withD = CompanionHistory.replay(draws, List.of(a, b, c, d));
        CompanionHistory withoutD = CompanionHistory.replay(draws, List.of(a, b, c));

        assertThat(withD.cycleStart(a.id())).isZero();
        assertThat(withoutD.cycleStart(a.id())).isEqualTo(2);
    }

    @Test
    void aMemberAddedAfterTheDrawsKeepsEveryOneElsesCycleOpen() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c)), number(2, group(a, c), group(b)),
                number(3, group(b, c), group(a)));

        CompanionHistory withoutD = CompanionHistory.replay(draws, List.of(a, b, c));
        CompanionHistory withD = CompanionHistory.replay(draws, List.of(a, b, c, d));

        assertThat(withoutD.cycleStart(a.id())).isEqualTo(2);
        assertThat(withD.cycleStart(a.id())).isZero();
        assertThat(withD.repeated(a.id(), b.id())).isTrue();
        assertThat(withD.repeated(a.id(), d.id())).isFalse();
    }

    @Test
    void theCurrentSpouseIsNeitherACompanionNorRequiredToCompleteTheCycle() {
        GroupMember marriedA = marriedTo(a, b);
        GroupMember marriedB = marriedTo(b, a);
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c)), number(2, group(a, c), group(b)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(marriedA, marriedB, c));

        assertThat(history.repeated(a.id(), b.id())).isFalse();
        assertThat(history.lastPosition(a.id(), b.id())).isZero();
        assertThat(history.cycleStart(a.id())).isEqualTo(2);
    }

    @Test
    void aDissolvedMarriageRecoversThePastMeetingsAndANewOneStopsCountingThem() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c, d)));

        CompanionHistory single = CompanionHistory.replay(draws, List.of(a, b, c, d));
        CompanionHistory married = CompanionHistory.replay(draws,
                List.of(marriedTo(a, b), marriedTo(b, a), c, d));

        assertThat(single.repeated(a.id(), b.id())).isTrue();
        assertThat(single.lastPosition(a.id(), b.id())).isEqualTo(1);
        assertThat(married.repeated(a.id(), b.id())).isFalse();
        assertThat(married.lastPosition(a.id(), b.id())).isZero();
        assertThat(married.repeated(c.id(), d.id())).isTrue();
    }

    @Test
    void sameInstantDrawsAreOrderedByIdWhateverTheListOrder() {
        Instant instant = UsedDraws.START;
        UsedDraw first = UsedDraws.withId(UUID.fromString("00000000-0000-0000-0000-000000000001"), instant,
                group(a, b), group(c, d));
        UsedDraw second = UsedDraws.withId(UUID.fromString("00000000-0000-0000-0000-000000000002"), instant,
                group(a, c), group(b, d));

        CompanionHistory forward = CompanionHistory.replay(List.of(first, second), List.of(a, b, c, d));
        CompanionHistory backward = CompanionHistory.replay(List.of(second, first), List.of(a, b, c, d));

        assertThat(forward.lastPosition(a.id(), b.id())).isEqualTo(1);
        assertThat(forward.lastPosition(a.id(), c.id())).isEqualTo(2);
        assertThat(backward.lastPosition(a.id(), b.id())).isEqualTo(1);
        assertThat(backward.lastPosition(a.id(), c.id())).isEqualTo(2);
    }

    @Test
    void idsOutsideTheRosterAreIgnored() {
        GroupMember stranger = GroupMembers.member("Stranger");
        List<UsedDraw> draws = List.of(number(1, group(a, b, stranger), group(c)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c));

        assertThat(history.repeated(a.id(), b.id())).isTrue();
        assertThat(history.repeated(a.id(), c.id())).isFalse();
        assertThat(history.cycleStart(a.id())).isZero();
    }

    @Test
    void aPairIsRepeatedWhenTheMeetingIsInTheCurrentCycleOfEitherOfThem() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c)), number(2, group(a, c), group(b)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c));

        assertThat(history.cycleStart(a.id())).isEqualTo(2);
        assertThat(history.cycleStart(b.id())).isZero();
        assertThat(history.repeated(a.id(), b.id())).isTrue();
        assertThat(history.repeated(b.id(), a.id())).isTrue();
    }

    @Test
    void aPairOutsideTheCurrentCycleOfBothOnlyKeepsItsRecency() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c)), number(2, group(a, c), group(b)),
                number(3, group(b, c), group(a)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c));

        assertThat(history.repeated(a.id(), b.id())).isFalse();
        assertThat(history.lastPosition(a.id(), b.id())).isEqualTo(1);
    }

    @Test
    void lastPositionIsThePositionOfTheMostRecentMeetingAmongTheRetainedDraws() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c, d)), number(2, group(a, c), group(b, d)),
                number(3, group(a, b), group(c, d)));

        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c, d));

        assertThat(history.lastPosition(a.id(), b.id())).isEqualTo(3);
        assertThat(history.lastPosition(a.id(), c.id())).isEqualTo(2);
        assertThat(history.lastPosition(c.id(), d.id())).isEqualTo(3);
    }

    @Test
    void theCostOfACandidateAddsRepeatsAndRecencyOfTheCouplesPutTogether() {
        List<UsedDraw> draws = List.of(number(1, group(a, b), group(c, d)));
        CompanionHistory history = CompanionHistory.replay(draws, List.of(a, b, c, d));

        Draw same = new Draw(List.of(new Group(1, List.of(a, b)), new Group(2, List.of(c, d))));
        Draw different = new Draw(List.of(new Group(1, List.of(a, c)), new Group(2, List.of(b, d))));

        assertThat(history.costOf(same)).isEqualTo(new DrawCost(2, 2));
        assertThat(history.costOf(different)).isEqualTo(new DrawCost(0, 0));
    }

    @Test
    void sixtyIdenticalDrawsOfALargeRosterKeepRepeatsAndRecencyExact() {
        List<GroupMember> roster = IntStream.range(0, 200).mapToObj(index -> GroupMembers.member("M" + index))
                .toList();
        List<GroupMember> firstHalf = roster.subList(0, 100);
        List<GroupMember> secondHalf = roster.subList(100, 200);
        List<UsedDraw> draws = IntStream.rangeClosed(1, 60).mapToObj(order -> number(order, firstHalf, secondHalf))
                .toList();
        CompanionHistory history = CompanionHistory.replay(draws, roster);

        DrawCost cost = history.costOf(new Draw(List.of(new Group(1, firstHalf), new Group(2, secondHalf))));

        assertThat(cost).isEqualTo(new DrawCost(9900, 9900L * 60));
    }
}
