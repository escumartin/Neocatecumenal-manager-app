package io.github.escumartin.neocatecumenal.groups.infrastructure.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.out.UsedDrawRepository;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class UsedDrawJpaAdapterIT {

    private static final Instant BASE = Instant.parse("2026-11-25T10:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private UsedDrawRepository draws;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final UUID community = UUID.randomUUID();

    @BeforeEach
    void emptyTables() {
        jdbc.execute("truncate groups_used_draw cascade");
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactionManager);
    }

    private static Map<MemberRef, Integer> members(MemberRef... refs) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        for (int index = 0; index < refs.length; index++) {
            groupOf.put(refs[index], index % 2 + 1);
        }
        return groupOf;
    }

    private static MemberRef ref() {
        return new MemberRef(UUID.randomUUID());
    }

    private UsedDraw draw(UUID communityId, Instant markedAt, MemberRef... refs) {
        return new UsedDraw(UUID.randomUUID(), communityId, 3, markedAt.truncatedTo(ChronoUnit.MICROS),
                members(refs));
    }

    private UsedDraw draw(UUID id, Instant markedAt) {
        return new UsedDraw(id, community, 3, markedAt, members(ref(), ref()));
    }

    @Test
    void findByCommunityOrdersByMarkingDateThenId() {
        UUID small = new UUID(0, 1);
        UUID large = new UUID(0, 2);
        UsedDraw late = draw(community, BASE.plusSeconds(60), ref(), ref());
        UsedDraw tieLarge = draw(large, BASE);
        UsedDraw tieSmall = draw(small, BASE);
        draws.insertIfAbsent(late);
        draws.insertIfAbsent(tieLarge);
        draws.insertIfAbsent(tieSmall);

        assertThat(draws.findByCommunity(community)).extracting(UsedDraw::id)
                .containsExactly(small, large, late.id());
    }

    @Test
    void findByCommunityReturnsOnlyThatCommunity() {
        draws.insertIfAbsent(draw(community, BASE, ref(), ref()));
        draws.insertIfAbsent(draw(UUID.randomUUID(), BASE, ref(), ref()));

        assertThat(draws.findByCommunity(community)).hasSize(1);
    }

    @Test
    void aStoredDrawIsReadBackWithItsGroupsAndMembers() {
        MemberRef first = ref();
        MemberRef second = ref();
        MemberRef third = ref();
        UsedDraw stored = new UsedDraw(UUID.randomUUID(), community, 3, BASE, Map.of(first, 1, second, 3, third, 3));
        draws.insertIfAbsent(stored);

        UsedDraw read = draws.findById(stored.id()).orElseThrow();

        assertThat(read).isEqualTo(stored);
        assertThat(read.communityId()).isEqualTo(community);
        assertThat(read.groupCount()).isEqualTo(3);
        assertThat(read.markedAt()).isEqualTo(BASE);
    }

    @Test
    void anUnknownDrawIsEmpty() {
        assertThat(draws.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void insertingTheSameDrawTwiceStoresItOnce() {
        UsedDraw stored = draw(community, BASE, ref(), ref());

        assertThat(draws.insertIfAbsent(stored)).isTrue();
        assertThat(draws.insertIfAbsent(stored)).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member", Integer.class)).isEqualTo(2);
    }

    @Test
    void deleteAllRemovesTheDrawsAndTheirMembers() {
        UsedDraw first = draw(community, BASE, ref(), ref());
        UsedDraw second = draw(community, BASE.plusSeconds(1), ref(), ref());
        draws.insertIfAbsent(first);
        draws.insertIfAbsent(second);

        draws.deleteAll(Set.of(first.id()));

        assertThat(draws.findByCommunity(community)).extracting(UsedDraw::id).containsExactly(second.id());
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member", Integer.class)).isEqualTo(2);
    }

    @Test
    void deleteAllWithNoIdsChangesNothing() {
        draws.insertIfAbsent(draw(community, BASE, ref(), ref()));

        draws.deleteAll(Set.of());

        assertThat(draws.findByCommunity(community)).hasSize(1);
    }

    @Test
    void removeMemberTakesTheMemberOutOfEveryDraw() {
        MemberRef leaving = ref();
        UsedDraw first = draw(community, BASE, leaving, ref(), ref());
        UsedDraw second = draw(community, BASE.plusSeconds(1), leaving, ref());
        draws.insertIfAbsent(first);
        draws.insertIfAbsent(second);

        draws.removeMember(leaving.value());

        assertThat(draws.findByCommunity(community)).allSatisfy(
                draw -> assertThat(draw.groupOf()).doesNotContainKey(leaving));
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member where member_id = ?",
                Integer.class, leaving.value())).isZero();
    }

    @Test
    void removeMembersNotInKeepsTheCurrentMembersAndCountsTheRemoved() {
        MemberRef staying = ref();
        MemberRef alsoStaying = ref();
        MemberRef gone = ref();
        MemberRef alsoGone = ref();
        draws.insertIfAbsent(draw(community, BASE, staying, alsoStaying, gone, alsoGone));
        MemberRef elsewhere = ref();
        draws.insertIfAbsent(draw(UUID.randomUUID(), BASE, elsewhere, ref()));

        int removed = draws.removeMembersNotIn(community, Set.of(staying.value(), alsoStaying.value()));

        assertThat(removed).isEqualTo(2);
        assertThat(draws.findByCommunity(community).get(0).groupOf()).containsOnlyKeys(staying, alsoStaying);
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw_member where member_id = ?",
                Integer.class, elsewhere.value())).isOne();
    }

    @Test
    void removeMembersNotInWithAnEmptyRosterRemovesEveryMemberOfTheCommunity() {
        draws.insertIfAbsent(draw(community, BASE, ref(), ref()));

        assertThat(draws.removeMembersNotIn(community, Set.of())).isEqualTo(2);
    }

    @Test
    void drawsLeftWithFewerThanTwoMembersAreNotReadAndCanBeDeleted() {
        MemberRef leaving = ref();
        MemberRef staying = ref();
        UsedDraw undersized = draw(community, BASE, leaving, staying);
        UsedDraw healthy = draw(community, BASE.plusSeconds(1), ref(), ref(), ref());
        draws.insertIfAbsent(undersized);
        draws.insertIfAbsent(healthy);
        draws.removeMember(leaving.value());

        assertThat(draws.findByCommunity(community)).extracting(UsedDraw::id).containsExactly(healthy.id());
        assertThat(draws.findById(undersized.id())).isEmpty();
        assertThat(draws.deleteUndersized(community)).isOne();
        assertThat(jdbc.queryForObject("select count(*) from groups_used_draw", Integer.class)).isOne();
    }

    @Test
    void communitiesWithHistoryListsEachOnceAndOnlyThoseWithDraws() {
        UUID other = UUID.randomUUID();
        draws.insertIfAbsent(draw(community, BASE, ref(), ref()));
        draws.insertIfAbsent(draw(community, BASE.plusSeconds(1), ref(), ref()));
        draws.insertIfAbsent(draw(other, BASE, ref(), ref()));

        assertThat(draws.communitiesWithHistory()).containsExactlyInAnyOrder(community, other);
    }

    @Test
    void communitiesWithHistoryIsEmptyWithoutDraws() {
        assertThat(draws.communitiesWithHistory()).isEmpty();
    }

    @Test
    void lockCommunitySerializesTransactionsOfTheSameCommunity() throws Exception {
        CountDownLatch firstHoldsLock = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicBoolean secondEntered = new AtomicBoolean();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> transaction().executeWithoutResult(status -> {
                draws.lockCommunity(community);
                firstHoldsLock.countDown();
                awaitQuietly(releaseFirst);
            }));
            assertThat(firstHoldsLock.await(10, TimeUnit.SECONDS)).isTrue();
            Future<?> second = executor.submit(() -> transaction().executeWithoutResult(status -> {
                draws.lockCommunity(community);
                secondEntered.set(true);
            }));

            Thread.sleep(500);
            assertThat(secondEntered).isFalse();
            releaseFirst.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);

            assertThat(secondEntered).isTrue();
        } finally {
            releaseFirst.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void lockCommunityDoesNotBlockOtherCommunities() throws Exception {
        CountDownLatch firstHoldsLock = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> transaction().executeWithoutResult(status -> {
                draws.lockCommunity(community);
                firstHoldsLock.countDown();
                awaitQuietly(releaseFirst);
            }));
            assertThat(firstHoldsLock.await(10, TimeUnit.SECONDS)).isTrue();

            Future<?> other = executor.submit(() -> transaction().executeWithoutResult(
                    status -> draws.lockCommunity(UUID.randomUUID())));

            other.get(5, TimeUnit.SECONDS);
            releaseFirst.countDown();
            first.get(10, TimeUnit.SECONDS);
        } finally {
            releaseFirst.countDown();
            executor.shutdownNow();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(15, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
