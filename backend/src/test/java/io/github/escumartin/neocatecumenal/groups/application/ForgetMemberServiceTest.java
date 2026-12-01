package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.application.service.ForgetMemberService;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraws;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ForgetMemberServiceTest {

    private final FakeCommunityRosters rosters = new FakeCommunityRosters();
    private final FakeUsedDraws usedDraws = new FakeUsedDraws();
    private final FakeDrawTickets tickets = new FakeDrawTickets();
    private final RecordingGroupsMetrics metrics = new RecordingGroupsMetrics();
    private final ForgetMemberService service = new ForgetMemberService(rosters, usedDraws, tickets,
            Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC), metrics);
    private final UUID community = UsedDraws.COMMUNITY;
    private final GroupMember a = GroupMembers.member("A", "One");
    private final GroupMember b = GroupMembers.member("B", "Two");
    private final GroupMember c = GroupMembers.member("C", "Three");
    private final GroupMember d = GroupMembers.member("D", "Four");
    private final GroupMember e = GroupMembers.member("E", "Five");

    private void rosterOf(GroupMember... members) {
        rosters.put(community, new Roster(true, List.of(members)));
    }

    @Test
    void aDeletedMemberLeavesEveryDrawAndTheRestOfEachDrawIsIntact() {
        rosterOf(a, b, c, d);
        UsedDraw first = UsedDraws.number(1, List.of(a, e), List.of(b, c, d));
        UsedDraw second = UsedDraws.number(2, List.of(a, b), List.of(c, d, e));
        usedDraws.add(first);
        usedDraws.add(second);

        service.memberDeleted(e.id().value(), community);

        assertThat(usedDraws.stored.get(first.id()).groupOf()).containsOnlyKeys(a.id(), b.id(), c.id(), d.id());
        assertThat(usedDraws.stored.get(second.id()).groupOf()).containsOnlyKeys(a.id(), b.id(), c.id(), d.id());
        assertThat(usedDraws.stored.get(first.id()).groupOf().get(a.id())).isEqualTo(1);
        assertThat(usedDraws.stored.get(second.id()).groupOf().get(c.id())).isEqualTo(2);
    }

    @Test
    void drawsLeftWithFewerThanTwoMembersAreDeleted() {
        rosterOf(a, b);
        UsedDraw pair = UsedDraws.number(1, List.of(a), List.of(e));
        UsedDraw trio = UsedDraws.number(2, List.of(a, e), List.of(b));
        usedDraws.add(pair);
        usedDraws.add(trio);

        service.memberDeleted(e.id().value(), community);

        assertThat(usedDraws.stored).doesNotContainKey(pair.id());
        assertThat(usedDraws.stored.get(trio.id()).groupOf()).containsOnlyKeys(a.id(), b.id());
    }

    @Test
    void deletingAppliesTheHistoryRetentionCap() {
        rosterOf(a, b, c, d);
        usedDraws.add(UsedDraws.number(0, List.of(a, e), List.of(c, d)));
        IntStream.rangeClosed(1, 61).forEach(order -> usedDraws.add(UsedDraws.number(order, List.of(a, b),
                List.of(c, d))));

        service.memberDeleted(e.id().value(), community);

        assertThat(usedDraws.stored).hasSize(60);
        assertThat(usedDraws.all().getFirst().markedAt()).isEqualTo(UsedDraws.START.plusSeconds(2));
    }

    @Test
    void theDrawsPurgedWhileForgettingAreRevokedAndCounted() {
        rosterOf(a, b, c, d);
        UsedDraw oldest = UsedDraws.number(0, List.of(a, e), List.of(c, d));
        usedDraws.add(oldest);
        IntStream.rangeClosed(1, 61).forEach(order -> usedDraws.add(UsedDraws.number(order, List.of(a, b),
                List.of(c, d))));

        service.memberDeleted(e.id().value(), community);

        assertThat(tickets.revoked).hasSize(2).contains(oldest.id());
        assertThat(metrics.purged).isEqualTo(2);
    }

    @Test
    void deletingLocksTheCommunity() {
        rosterOf(a, b, c, d);

        service.memberDeleted(e.id().value(), community);

        assertThat(usedDraws.calls).contains("lockCommunity:" + community);
    }

    @Test
    void aTransferredMemberLeavesOnlyTheDrawsOfTheOriginCommunity() {
        rosterOf(a, b, c, d);
        UsedDraw origin = UsedDraws.number(1, List.of(a, e), List.of(b, c, d));
        UUID elsewhere = UUID.randomUUID();
        UsedDraw foreign = UsedDraws.of(UUID.randomUUID(), elsewhere, Instant.parse("2026-02-01T10:00:00Z"),
                Map.of(e.id(), 1, new MemberRef(UUID.randomUUID()), 2), 2);
        usedDraws.add(origin);
        usedDraws.add(foreign);

        service.memberTransferred(e.id().value(), community);

        assertThat(usedDraws.stored.get(origin.id()).groupOf()).doesNotContainKey(e.id());
        assertThat(usedDraws.stored.get(foreign.id()).groupOf()).containsKey(e.id());
    }

    @Test
    void aTransferDeletesOriginDrawsLeftWithFewerThanTwoMembers() {
        rosterOf(a);
        UsedDraw pair = UsedDraws.number(1, List.of(a), List.of(e));
        usedDraws.add(pair);

        service.memberTransferred(e.id().value(), community);

        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void aTransferAppliesTheHistoryRetentionCap() {
        rosterOf(a, b, c, d);
        usedDraws.add(UsedDraws.number(0, List.of(a, e), List.of(c, d)));
        IntStream.rangeClosed(1, 61).forEach(order -> usedDraws.add(UsedDraws.number(order, List.of(a, b),
                List.of(c, d))));

        service.memberTransferred(e.id().value(), community);

        assertThat(usedDraws.stored).hasSize(60);
    }
}
