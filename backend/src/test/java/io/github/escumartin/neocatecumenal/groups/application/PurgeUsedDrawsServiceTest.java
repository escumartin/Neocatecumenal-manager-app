package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.application.port.in.PurgeUsedDraws.PurgeReport;
import io.github.escumartin.neocatecumenal.groups.application.service.PurgeUsedDrawsService;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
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

class PurgeUsedDrawsServiceTest {

    private final FakeCommunityRosters rosters = new FakeCommunityRosters();
    private final FakeUsedDraws usedDraws = new FakeUsedDraws();
    private final FakeDrawTickets tickets = new FakeDrawTickets();
    private final RecordingGroupsMetrics metrics = new RecordingGroupsMetrics();
    private final CountingTransactions transactions = new CountingTransactions();
    private final PurgeUsedDrawsService service = new PurgeUsedDrawsService(rosters, usedDraws, tickets,
            Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC), metrics, transactions);
    private final UUID community = UsedDraws.COMMUNITY;
    private final GroupMember a = GroupMembers.member("A", "One");
    private final GroupMember b = GroupMembers.member("B", "Two");
    private final GroupMember c = GroupMembers.member("C", "Three");
    private final GroupMember gone = GroupMembers.member("G", "Gone");

    @Test
    void membersOutsideTheRosterAreRemovedAndUndersizedDrawsDeleted() {
        rosters.put(community, new Roster(true, List.of(a, b, c)));
        UsedDraw intact = UsedDraws.number(1, List.of(a, b), List.of(c));
        UsedDraw undersized = UsedDraws.number(2, List.of(a), List.of(gone));
        UsedDraw trimmed = UsedDraws.number(3, List.of(a, gone), List.of(b, c));
        usedDraws.add(intact);
        usedDraws.add(undersized);
        usedDraws.add(trimmed);

        service.purgeAll();

        assertThat(usedDraws.stored).doesNotContainKey(undersized.id());
        assertThat(usedDraws.stored.get(intact.id())).isEqualTo(intact);
        assertThat(usedDraws.stored.get(trimmed.id()).groupOf()).containsOnlyKeys(a.id(), b.id(), c.id());
    }

    @Test
    void theRetentionCapIsApplied() {
        rosters.put(community, new Roster(true, List.of(a, b, c)));
        IntStream.rangeClosed(1, 62).forEach(order -> usedDraws.add(UsedDraws.number(order, List.of(a, b),
                List.of(c))));

        service.purgeAll();

        assertThat(usedDraws.stored).hasSize(60);
    }

    @Test
    void aCommunityWithoutRosterLosesItsHistory() {
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c)));

        service.purgeAll();

        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void everyCommunityWithHistoryIsReconciled() {
        UUID second = UUID.randomUUID();
        rosters.put(community, new Roster(true, List.of(a, b, c)));
        rosters.put(second, new Roster(true, List.of(a, b)));
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c)));
        usedDraws.add(UsedDraws.of(UUID.randomUUID(), second, UsedDraws.START, Map.of(a.id(), 1, b.id(), 2), 2));

        service.purgeAll();

        assertThat(rosters.asked).contains(community, second);
        assertThat(usedDraws.stored).hasSize(2);
    }

    @Test
    void theRetentionCapPurgesAndRevokesTheOldestDrawsWithoutTouchingTheRest() {
        rosters.put(community, new Roster(true, List.of(a, b, c)));
        List<UsedDraw> draws = IntStream.rangeClosed(1, 62)
                .mapToObj(order -> UsedDraws.number(order, List.of(a, b), List.of(c))).toList();
        draws.forEach(usedDraws::add);

        service.purgeAll();
        PurgeReport second = service.purgeAll();

        assertThat(tickets.revoked).containsExactlyInAnyOrder(draws.get(0).id(), draws.get(1).id());
        assertThat(second.rows()).isZero();
        assertThat(metrics.purged).isEqualTo(2);
    }

    @Test
    void eachCommunityIsReconciledInItsOwnTransaction() {
        UUID second = UUID.randomUUID();
        rosters.put(community, new Roster(true, List.of(a, b, c)));
        rosters.put(second, new Roster(true, List.of(a, b)));
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c)));
        usedDraws.add(UsedDraws.of(UUID.randomUUID(), second, UsedDraws.START, Map.of(a.id(), 1, b.id(), 2), 2));

        PurgeReport report = service.purgeAll();

        assertThat(transactions.executions).isEqualTo(2);
        assertThat(report.communities()).isEqualTo(2);
        assertThat(report.failed()).isZero();
    }

    @Test
    void aFailureInOneCommunityDoesNotStopTheOthersAndIsReported() {
        UUID broken = UUID.randomUUID();
        rosters.put(community, new Roster(false, List.of(a, b, c)));
        rosters.put(broken, new Roster(true, List.of(a, b)));
        usedDraws.add(UsedDraws.of(UUID.randomUUID(), broken, UsedDraws.START, Map.of(a.id(), 1, b.id(), 2), 2));
        usedDraws.add(UsedDraws.number(1, List.of(a, gone), List.of(b, c)));
        rosters.failFor(broken);

        PurgeReport report = service.purgeAll();

        assertThat(report.failed()).isEqualTo(1);
        assertThat(report.communities()).isEqualTo(2);
        assertThat(usedDraws.stored.values().stream().filter(draw -> draw.communityId().equals(community))
                .findFirst().orElseThrow().groupOf()).containsOnlyKeys(a.id(), b.id(), c.id());
    }

    @Test
    void theReportCountsTheRowsRemovedAcrossCommunities() {
        rosters.put(community, new Roster(true, List.of(a, b, c)));
        usedDraws.add(UsedDraws.number(1, List.of(a, gone), List.of(b, c)));
        usedDraws.add(UsedDraws.number(2, List.of(a, b), List.of(c)));

        PurgeReport report = service.purgeAll();

        assertThat(report.rows()).isEqualTo(1);
    }
}
