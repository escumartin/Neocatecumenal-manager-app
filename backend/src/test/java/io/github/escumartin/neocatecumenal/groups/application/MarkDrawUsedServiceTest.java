package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.groups.application.port.in.MarkResult;
import io.github.escumartin.neocatecumenal.groups.application.port.in.UsedDrawView;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.service.MarkDrawUsedService;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsFieldInvalid;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import io.github.escumartin.neocatecumenal.groups.domain.Requesters;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraws;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MarkDrawUsedServiceTest {

    private static final Instant ISSUED = Instant.parse("2026-11-30T10:00:00Z");
    private static final Instant MARKED = Instant.parse("2026-11-30T10:05:00Z");

    private final FakeCommunityRosters rosters = new FakeCommunityRosters();
    private final FakeUsedDraws usedDraws = new FakeUsedDraws();
    private final FakeDrawTickets tickets = new FakeDrawTickets();
    private final UUID own = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final GroupMember a = GroupMembers.member("A", "One");
    private final GroupMember b = GroupMembers.member("B", "Two");
    private final GroupMember c = GroupMembers.member("C", "Three");
    private final GroupMember d = GroupMembers.member("D", "Four");
    private final Requester moderator = Requesters.of(RequesterRole.MODERATOR, own);
    private Instant now = MARKED;
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };
    private final RecordingGroupsMetrics metrics = new RecordingGroupsMetrics();
    private final MarkDrawUsedService service = new MarkDrawUsedService(rosters, usedDraws, tickets, clock, metrics);

    private PendingDraw pendingOf(UUID community, GroupMember... members) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        for (int index = 0; index < members.length; index++) {
            groupOf.put(members[index].id(), 1 + index / 2);
        }
        return new PendingDraw(UUID.randomUUID(), community, ISSUED, 2, groupOf);
    }

    private String tokenFor(PendingDraw pending) {
        return tickets.issue(Requesters.USER, pending);
    }

    private void rosterOf(GroupMember... members) {
        rosters.put(own, new Roster(true, List.of(members)));
    }

    @Test
    void markingStoresTheMomentAndTheGroupsWithTheirCurrentMembers() {
        rosterOf(a, b, c, d);
        PendingDraw pending = pendingOf(own, a, b, c, d);

        MarkResult result = service.mark(moderator, tokenFor(pending));

        assertThat(result.created()).isTrue();
        UsedDraw stored = usedDraws.stored.get(pending.drawId());
        assertThat(stored.markedAt()).isEqualTo(MARKED);
        assertThat(stored.communityId()).isEqualTo(own);
        assertThat(stored.groupCount()).isEqualTo(2);
        assertThat(stored.groupOf()).isEqualTo(pending.groupOf());
        UsedDrawView view = result.draw();
        assertThat(view.id()).isEqualTo(pending.drawId());
        assertThat(view.markedAt()).isEqualTo(MARKED);
        assertThat(view.groups()).hasSize(2);
        assertThat(view.groups().get(0).members()).containsExactlyInAnyOrder(a, b);
        assertThat(view.groups().get(1).members()).containsExactlyInAnyOrder(c, d);
    }

    @Test
    void markingTheSameTokenAgainReturnsTheStoredDrawWithoutDuplicatingIt() {
        rosterOf(a, b, c, d);
        String token = tokenFor(pendingOf(own, a, b, c, d));
        MarkResult first = service.mark(moderator, token);
        now = MARKED.plusSeconds(60);

        MarkResult second = service.mark(moderator, token);

        assertThat(second.created()).isFalse();
        assertThat(second.draw()).isEqualTo(first.draw());
        assertThat(second.draw().markedAt()).isEqualTo(MARKED);
        assertThat(usedDraws.stored).hasSize(1);
    }

    @Test
    void markingAfterTheDrawWasDeletedIsExpiredAndStoresNothing() {
        rosterOf(a, b, c, d);
        PendingDraw pending = pendingOf(own, a, b, c, d);
        String token = tokenFor(pending);
        service.mark(moderator, token);
        usedDraws.stored.remove(pending.drawId());
        tickets.revoke(pending.drawId(), now);

        assertThatThrownBy(() -> service.mark(moderator, token)).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo("DRAW_EXPIRED"));
        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void aDrawRevokedWhileWaitingForTheCommunityLockIsExpiredAndStoresNothing() {
        rosterOf(a, b, c, d);
        PendingDraw pending = pendingOf(own, a, b, c, d);
        String token = tokenFor(pending);
        usedDraws.onLock = () -> tickets.revoke(pending.drawId(), now);

        assertThatThrownBy(() -> service.mark(moderator, token)).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo("DRAW_EXPIRED"));
        assertThat(usedDraws.stored).isEmpty();
        assertThat(metrics.marked).contains(GroupsMetrics.MarkOutcome.EXPIRED);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void aMissingOrBlankTokenIsAFieldErrorNotAnExpiry(String token) {
        rosterOf(a, b, c, d);

        assertThatThrownBy(() -> service.mark(moderator, token)).isInstanceOfSatisfying(GroupsFieldInvalid.class,
                e -> {
                    assertThat(e.field()).isEqualTo("drawToken");
                    assertThat(e.code()).isEqualTo("REQUIRED");
                });
        assertThat(metrics.marked).isEmpty();
    }

    @Test
    void aTokenIssuedToAnotherUserIsExpired() {
        rosterOf(a, b, c, d);
        String token = tokenFor(pendingOf(own, a, b, c, d));
        Requester other = new Requester(UUID.randomUUID(), RequesterRole.MODERATOR, own);

        assertThatThrownBy(() -> service.mark(other, token)).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo("DRAW_EXPIRED"));
        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void theDrawsPurgedByTheRetentionAreRevokedSoTheirTokensCannotBringThemBack() {
        List<GroupMember> roster = IntStream.range(0, 20).mapToObj(index -> GroupMembers.member("M" + index))
                .toList();
        rosters.put(own, new Roster(true, roster));
        UsedDraw oldest = null;
        for (int order = 1; order <= 60; order++) {
            UsedDraw draw = UsedDraws.number(order, roster.subList(0, 2), roster.subList(2, 20));
            UsedDraw inOwn = UsedDraws.of(draw.id(), own, draw.markedAt(), draw.groupOf(), 2);
            oldest = oldest == null ? inOwn : oldest;
            usedDraws.add(inOwn);
        }
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        roster.forEach(member -> groupOf.put(member.id(), roster.indexOf(member) < 2 ? 1 : 2));

        service.mark(moderator, tokenFor(new PendingDraw(UUID.randomUUID(), own, ISSUED, 2, groupOf)));

        assertThat(tickets.revoked).containsExactly(oldest.id());
        assertThat(tickets.revokedAt).containsExactly(MARKED);
        assertThat(metrics.purged).isEqualTo(1);
    }

    @Test
    void markingCountsCreatedExistingAndExpired() {
        rosterOf(a, b, c, d);
        String token = tokenFor(pendingOf(own, a, b, c, d));
        String unknown = "unknown";

        service.mark(moderator, token);
        service.mark(moderator, token);
        assertThatThrownBy(() -> service.mark(moderator, unknown)).isInstanceOf(GroupsDomainException.class);

        assertThat(metrics.marked).containsExactly(GroupsMetrics.MarkOutcome.CREATED,
                GroupsMetrics.MarkOutcome.EXISTING, GroupsMetrics.MarkOutcome.EXPIRED);
    }

    @Test
    void aDrawStoredByAnotherTransactionCountsAsExisting() {
        rosterOf(a, b, c, d);
        PendingDraw pending = pendingOf(own, a, b, c, d);
        usedDraws.insertedByAnotherTransaction = UsedDraws.of(pending.drawId(), own, MARKED.minusSeconds(1),
                pending.groupOf(), 2);

        service.mark(moderator, tokenFor(pending));

        assertThat(metrics.marked).containsExactly(GroupsMetrics.MarkOutcome.EXISTING);
    }

    @Test
    void aDrawWithFewerThanTwoCurrentMembersCountsAsExpired() {
        rosterOf(a);

        assertThatThrownBy(() -> service.mark(moderator, tokenFor(pendingOf(own, a, b, c, d))))
                .isInstanceOf(GroupsDomainException.class);

        assertThat(metrics.marked).containsExactly(GroupsMetrics.MarkOutcome.EXPIRED);
    }

    @Test
    void aMemberRemovedBetweenDrawingAndMarkingIsLeftOut() {
        rosterOf(a, b, d);
        PendingDraw pending = pendingOf(own, a, b, c, d);

        MarkResult result = service.mark(moderator, tokenFor(pending));

        assertThat(usedDraws.stored.get(pending.drawId()).groupOf()).containsOnlyKeys(a.id(), b.id(), d.id());
        assertThat(result.draw().groups().stream().flatMap(group -> group.members().stream()).toList())
                .containsExactlyInAnyOrder(a, b, d);
        assertThat(result.draw().groups()).hasSize(2);
    }

    @Test
    void aMemberAddedAfterTheDrawDoesNotAppear() {
        GroupMember late = GroupMembers.member("Late");
        rosterOf(a, b, c, d, late);
        PendingDraw pending = pendingOf(own, a, b, c, d);

        MarkResult result = service.mark(moderator, tokenFor(pending));

        assertThat(usedDraws.stored.get(pending.drawId()).groupOf()).doesNotContainKey(late.id());
        assertThat(result.draw().groups().stream().flatMap(group -> group.members().stream()).toList())
                .doesNotContain(late);
    }

    @Test
    void currentNamesComeFromTheRosterNotFromTheToken() {
        GroupMember renamed = new GroupMember(a.id(), "Renamed", a.surnames(), a.spouse());
        rosterOf(renamed, b, c, d);

        MarkResult result = service.mark(moderator, tokenFor(pendingOf(own, a, b, c, d)));

        assertThat(result.draw().groups().get(0).members()).extracting(GroupMember::givenName)
                .containsExactlyInAnyOrder("Renamed", "B");
    }

    @Test
    void spousesInTheSameGroupAreListedOneAfterTheOther() {
        List<GroupMember> couple = GroupMembers.couple("Ana", "Luis");
        rosterOf(couple.get(0), a, couple.get(1), b);
        PendingDraw pending = pendingOf(own, couple.get(0), a, couple.get(1), b);
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        groupOf.put(couple.get(0).id(), 1);
        groupOf.put(couple.get(1).id(), 1);
        groupOf.put(a.id(), 1);
        groupOf.put(b.id(), 2);

        MarkResult result = service.mark(moderator, tokenFor(new PendingDraw(pending.drawId(), own, ISSUED, 2,
                groupOf)));

        assertThat(result.draw().groups().get(0).members()).containsExactly(couple.get(0), couple.get(1), a);
    }

    @Test
    void aDrawWithFewerThanTwoCurrentMembersLeftIsExpired() {
        rosterOf(a);
        PendingDraw pending = pendingOf(own, a, b, c, d);

        assertThatThrownBy(() -> service.mark(moderator, tokenFor(pending))).isInstanceOfSatisfying(
                GroupsDomainException.class, e -> assertThat(e.code()).isEqualTo("DRAW_EXPIRED"));
        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void aRegisteredUserCannotMarkEvenWithAValidToken() {
        rosterOf(a, b, c, d);
        String token = tokenFor(pendingOf(own, a, b, c, d));

        assertThatThrownBy(() -> service.mark(Requesters.of(RequesterRole.REGISTERED, own), token))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("FORBIDDEN"));
        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void aModeratorOfAnotherCommunityCannotMark() {
        rosterOf(a, b, c, d);
        String token = tokenFor(pendingOf(own, a, b, c, d));

        assertThatThrownBy(() -> service.mark(Requesters.of(RequesterRole.MODERATOR, other), token))
                .isInstanceOfSatisfying(GroupsDomainException.class,
                        e -> assertThat(e.code()).isEqualTo("FORBIDDEN"));
        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void anAdministratorMarksTheDrawOfAnyCommunity() {
        rosterOf(a, b, c, d);
        PendingDraw pending = pendingOf(own, a, b, c, d);

        MarkResult result = service.mark(Requesters.of(RequesterRole.ADMINISTRATOR, other), tokenFor(pending));

        assertThat(result.created()).isTrue();
        assertThat(usedDraws.stored.get(pending.drawId()).communityId()).isEqualTo(own);
    }

    @Test
    void aDeactivatedCommunityRejectsMarking() {
        rosters.put(own, new Roster(false, List.of(a, b, c, d)));
        String token = tokenFor(pendingOf(own, a, b, c, d));

        assertThatThrownBy(() -> service.mark(moderator, token)).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo("COMMUNITY_DEACTIVATED"));
        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void anUnknownOrExpiredTokenIsExpired() {
        rosterOf(a, b, c, d);
        String token = tokenFor(pendingOf(own, a, b, c, d));
        tickets.expire(token);

        assertThatThrownBy(() -> service.mark(moderator, token)).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo("DRAW_EXPIRED"));
        assertThat(usedDraws.stored).isEmpty();
    }

    @Test
    void aTokenOfACommunityThatNoLongerExistsIsNotFound() {
        String token = tokenFor(pendingOf(own, a, b, c, d));

        assertThatThrownBy(() -> service.mark(moderator, token)).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
    }

    @Test
    void theCommunityIsLockedBeforeAnythingIsReadOrWritten() {
        rosterOf(a, b, c, d);

        service.mark(moderator, tokenFor(pendingOf(own, a, b, c, d)));

        assertThat(usedDraws.calls.getFirst()).isEqualTo("lockCommunity:" + own);
        assertThat(usedDraws.calls).contains("insertIfAbsent", "findByCommunity");
    }

    @Test
    void theRetentionRunsInTheSameCallAndTheSixtyFirstMarkingPurgesTheOldest() {
        List<GroupMember> roster = IntStream.range(0, 20).mapToObj(index -> GroupMembers.member("M" + index))
                .toList();
        rosters.put(own, new Roster(true, roster));
        List<UsedDraw> history = new ArrayList<>();
        for (int order = 1; order <= 60; order++) {
            UsedDraw draw = UsedDraws.number(order, roster.subList(0, 2), roster.subList(2, 20));
            UsedDraw inOwn = UsedDraws.of(draw.id(), own, draw.markedAt(), draw.groupOf(), 2);
            history.add(inOwn);
            usedDraws.add(inOwn);
        }
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        roster.forEach(member -> groupOf.put(member.id(), roster.indexOf(member) < 2 ? 1 : 2));
        PendingDraw pending = new PendingDraw(UUID.randomUUID(), own, ISSUED, 2, groupOf);

        service.mark(moderator, tokenFor(pending));

        assertThat(usedDraws.stored).hasSize(60);
        assertThat(usedDraws.stored).doesNotContainKey(history.getFirst().id());
        assertThat(usedDraws.stored).containsKey(pending.drawId());
    }

    @Test
    void aDrawThatCompletesEveryCycleIsAnsweredAndKeptWithTheRest() {
        rosterOf(a, b, c, d);
        usedDraws.add(UsedDraws.of(UUID.randomUUID(), own, ISSUED.minusSeconds(200),
                Map.of(a.id(), 1, b.id(), 1, c.id(), 2, d.id(), 2), 2));
        usedDraws.add(UsedDraws.of(UUID.randomUUID(), own, ISSUED.minusSeconds(100),
                Map.of(a.id(), 1, c.id(), 1, b.id(), 2, d.id(), 2), 2));
        PendingDraw pending = new PendingDraw(UUID.randomUUID(), own, ISSUED, 2,
                Map.of(a.id(), 1, d.id(), 1, b.id(), 2, c.id(), 2));

        MarkResult result = service.mark(moderator, tokenFor(pending));

        assertThat(result.created()).isTrue();
        assertThat(result.draw().id()).isEqualTo(pending.drawId());
        assertThat(usedDraws.stored).hasSize(3);
        assertThat(tickets.revoked).isEmpty();
    }

    @Test
    void twoDifferentDrawsMarkedOneAfterTheOtherAreBothStored() {
        rosterOf(a, b, c, d);
        PendingDraw first = new PendingDraw(UUID.randomUUID(), own, ISSUED, 2,
                Map.of(a.id(), 1, b.id(), 1, c.id(), 2, d.id(), 2));
        PendingDraw second = new PendingDraw(UUID.randomUUID(), own, ISSUED, 2,
                Map.of(a.id(), 1, c.id(), 1, b.id(), 2, d.id(), 2));

        service.mark(moderator, tokenFor(first));
        service.mark(moderator, tokenFor(second));

        assertThat(usedDraws.stored).containsOnlyKeys(first.drawId(), second.drawId());
    }

    @Test
    void aDrawStoredByAnotherTransactionInTheMeantimeIsReportedAsAlreadyStored() {
        rosterOf(a, b, c, d);
        PendingDraw pending = pendingOf(own, a, b, c, d);
        usedDraws.insertedByAnotherTransaction = UsedDraws.of(pending.drawId(), own, MARKED.minusSeconds(1),
                pending.groupOf(), 2);

        MarkResult result = service.mark(moderator, tokenFor(pending));

        assertThat(result.created()).isFalse();
        assertThat(result.draw().markedAt()).isEqualTo(MARKED.minusSeconds(1));
        assertThat(usedDraws.stored).hasSize(1);
    }

    @ParameterizedTest
    @EnumSource(value = RequesterRole.class, names = {"MODERATOR", "ADMINISTRATOR"})
    void everyManagerOfTheCommunityCanMark(RequesterRole role) {
        rosterOf(a, b, c, d);

        MarkResult result = service.mark(Requesters.of(role, own), tokenFor(pendingOf(own, a, b, c, d)));

        assertThat(result.created()).isTrue();
    }
}
