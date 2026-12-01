package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.groups.application.port.in.UsedDrawView;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.application.port.out.GroupsMetrics;
import io.github.escumartin.neocatecumenal.groups.application.service.DeleteUsedDrawService;
import io.github.escumartin.neocatecumenal.groups.application.service.ListUsedDrawsService;
import io.github.escumartin.neocatecumenal.groups.domain.CompanionHistory;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsFieldInvalid;
import io.github.escumartin.neocatecumenal.groups.domain.Requesters;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraw;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraws;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class UsedDrawsServicesTest {

    private final FakeCommunityRosters rosters = new FakeCommunityRosters();
    private final FakeUsedDraws usedDraws = new FakeUsedDraws();
    private final ListUsedDrawsService list = new ListUsedDrawsService(rosters, usedDraws);
    private final FakeDrawTickets tickets = new FakeDrawTickets();
    private final RecordingGroupsMetrics metrics = new RecordingGroupsMetrics();
    private final Instant now = Instant.parse("2026-11-30T10:00:00Z");
    private final DeleteUsedDrawService delete = new DeleteUsedDrawService(rosters, usedDraws, tickets,
            Clock.fixed(now, ZoneOffset.UTC), metrics);
    private final UUID community = UsedDraws.COMMUNITY;
    private final GroupMember a = GroupMembers.member("A", "One");
    private final GroupMember b = GroupMembers.member("B", "Two");
    private final GroupMember c = GroupMembers.member("C", "Three");
    private final GroupMember d = GroupMembers.member("D", "Four");
    private final Requester moderator = Requesters.of(RequesterRole.MODERATOR, community);
    private final Requester administrator = Requesters.of(RequesterRole.ADMINISTRATOR, UUID.randomUUID());

    private void rosterOf(GroupMember... members) {
        rosters.put(community, new Roster(true, List.of(members)));
    }

    private static void assertRejectedWith(Runnable action, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void drawsAreListedNewestFirstWithDateGroupsAndCurrentNames() {
        GroupMember renamed = new GroupMember(a.id(), "Renamed", a.surnames(), a.spouse());
        rosterOf(renamed, b, c, d);
        UsedDraw older = UsedDraws.number(1, List.of(a, b), List.of(c, d));
        UsedDraw newer = UsedDraws.number(2, List.of(a, c), List.of(b, d));
        usedDraws.add(older);
        usedDraws.add(newer);

        List<UsedDrawView> views = list.list(moderator, Optional.empty());

        assertThat(views).extracting(UsedDrawView::id).containsExactly(newer.id(), older.id());
        assertThat(views.get(0).markedAt()).isEqualTo(newer.markedAt());
        assertThat(views.get(0).groups()).hasSize(2);
        assertThat(views.get(0).groups().get(0).members()).extracting(GroupMember::givenName)
                .containsExactlyInAnyOrder("Renamed", "C");
    }

    @Test
    void membersAbsentFromTheRosterAreNotShown() {
        rosterOf(a, b, c);
        usedDraws.add(UsedDraws.number(1, List.of(a, d), List.of(b, c)));

        List<UsedDrawView> views = list.list(moderator, Optional.empty());

        assertThat(views.getFirst().groups().stream().flatMap(group -> group.members().stream()).toList())
                .containsExactlyInAnyOrder(a, b, c);
    }

    @Test
    void atMostSixtyDrawsAreListed() {
        rosterOf(a, b, c);
        IntStream.rangeClosed(1, 70).forEach(order -> usedDraws.add(UsedDraws.number(order, List.of(a, b),
                List.of(c))));

        assertThat(list.list(moderator, Optional.empty())).hasSize(60);
    }

    @Test
    void anAdministratorListsTheCommunityItAsksFor() {
        rosterOf(a, b, c);
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c)));

        assertThat(list.list(administrator, Optional.of(community))).hasSize(1);
    }

    @Test
    void anAdministratorMustSendTheCommunity() {
        rosterOf(a, b, c);

        assertThatThrownBy(() -> list.list(administrator, Optional.empty()))
                .isInstanceOfSatisfying(GroupsFieldInvalid.class, e -> assertThat(e.field()).isEqualTo("communityId"));
    }

    @Test
    void aRegisteredUserIsForbidden() {
        rosterOf(a, b, c);

        assertRejectedWith(() -> list.list(Requesters.of(RequesterRole.REGISTERED, community), Optional.empty()),
                "FORBIDDEN");
    }

    @Test
    void aModeratorAskingForAnotherCommunityIsForbidden() {
        rosterOf(a, b, c);

        assertRejectedWith(() -> list.list(moderator, Optional.of(UUID.randomUUID())), "FORBIDDEN");
    }

    @Test
    void anUnknownCommunityIsNotFound() {
        assertRejectedWith(() -> list.list(administrator, Optional.of(UUID.randomUUID())), "NOT_FOUND");
    }

    @Test
    void aDeactivatedCommunityCanStillBeListed() {
        rosters.put(community, new Roster(false, List.of(a, b, c)));
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c)));

        assertThat(list.list(moderator, Optional.empty())).hasSize(1);
    }

    @Test
    void deletingRemovesTheDrawForGood() {
        rosterOf(a, b, c, d);
        UsedDraw keep = UsedDraws.number(1, List.of(a, b), List.of(c, d));
        UsedDraw drop = UsedDraws.number(2, List.of(a, c), List.of(b, d));
        usedDraws.add(keep);
        usedDraws.add(drop);

        delete.delete(moderator, drop.id());

        assertThat(usedDraws.stored).containsOnlyKeys(keep.id());
    }

    @Test
    void deletingLocksTheCommunityBeforeWriting() {
        rosterOf(a, b, c, d);
        UsedDraw drop = UsedDraws.number(1, List.of(a, b), List.of(c, d));
        usedDraws.add(drop);

        delete.delete(moderator, drop.id());

        assertThat(usedDraws.calls).containsSubsequence("lockCommunity:" + community, "deleteAll");
    }

    @Test
    void deletingAppliesTheHistoryRetentionCap() {
        rosterOf(a, b, c);
        IntStream.rangeClosed(1, 62).forEach(order -> usedDraws.add(UsedDraws.number(order, List.of(a, b),
                List.of(c))));
        UsedDraw drop = UsedDraws.number(100, List.of(a, c), List.of(b));
        usedDraws.add(drop);

        delete.delete(moderator, drop.id());

        assertThat(usedDraws.stored).hasSize(60);
    }

    @Test
    void theHistoryAfterDeletingIgnoresTheDeletedDraw() {
        rosterOf(a, b, c, d);
        UsedDraw keep = UsedDraws.number(1, List.of(a, b), List.of(c, d));
        UsedDraw drop = UsedDraws.number(2, List.of(a, c), List.of(b, d));
        usedDraws.add(keep);
        usedDraws.add(drop);
        CompanionHistory before = CompanionHistory.replay(usedDraws.findByCommunity(community),
                List.of(a, b, c, d));

        delete.delete(moderator, drop.id());

        CompanionHistory after = CompanionHistory.replay(usedDraws.findByCommunity(community), List.of(a, b, c, d));
        assertThat(before.repeated(a.id(), c.id())).isTrue();
        assertThat(after.repeated(a.id(), c.id())).isFalse();
        assertThat(after.chronological()).extracting(UsedDraw::id).containsExactly(keep.id());
    }

    @Test
    void deletingRevokesTheDrawSoItsTokenCannotBringItBack() {
        rosterOf(a, b, c);
        UsedDraw draw = UsedDraws.number(1, List.of(a, b), List.of(c));
        usedDraws.add(draw);

        delete.delete(moderator, draw.id());

        assertThat(tickets.revoked).containsExactly(draw.id());
        assertThat(tickets.revokedAt).containsExactly(now);
        assertThat(metrics.deleted).containsExactly(GroupsMetrics.DeleteOutcome.DELETED);
    }

    @Test
    void deletingAnUnknownDrawCountsAsNotFoundAndRevokesNothing() {
        rosterOf(a, b, c);

        assertRejectedWith(() -> delete.delete(moderator, UUID.randomUUID()), "NOT_FOUND");

        assertThat(metrics.deleted).containsExactly(GroupsMetrics.DeleteOutcome.NOT_FOUND);
        assertThat(tickets.revoked).isEmpty();
    }

    @Test
    void theDrawsPurgedByTheRetentionAfterDeletingAreRevokedToo() {
        rosterOf(a, b, c);
        List<UsedDraw> history = IntStream.rangeClosed(1, 62).mapToObj(order -> UsedDraws.number(order,
                List.of(a, b), List.of(c))).toList();
        history.forEach(usedDraws::add);
        UsedDraw drop = UsedDraws.number(100, List.of(a, c), List.of(b));
        usedDraws.add(drop);

        delete.delete(moderator, drop.id());

        assertThat(tickets.revoked).containsExactlyInAnyOrder(drop.id(), history.get(0).id(), history.get(1).id());
        assertThat(metrics.purged).isEqualTo(2);
    }

    @Test
    void aRegisteredUserCannotDelete() {
        rosterOf(a, b, c);
        UsedDraw draw = UsedDraws.number(1, List.of(a, b), List.of(c));
        usedDraws.add(draw);

        assertRejectedWith(() -> delete.delete(Requesters.of(RequesterRole.REGISTERED, community), draw.id()),
                "FORBIDDEN");
        assertThat(usedDraws.stored).containsKey(draw.id());
    }

    @Test
    void aModeratorOfAnotherCommunityGetsNotFound() {
        rosterOf(a, b, c);
        UsedDraw draw = UsedDraws.number(1, List.of(a, b), List.of(c));
        usedDraws.add(draw);

        assertRejectedWith(() -> delete.delete(Requesters.of(RequesterRole.MODERATOR, UUID.randomUUID()),
                draw.id()), "NOT_FOUND");
        assertThat(usedDraws.stored).containsKey(draw.id());
    }

    @Test
    void anUnknownDrawIsNotFound() {
        rosterOf(a, b, c);

        assertRejectedWith(() -> delete.delete(moderator, UUID.randomUUID()), "NOT_FOUND");
    }

    @Test
    void aDeactivatedCommunityRejectsDeletingForEveryRole() {
        rosters.put(community, new Roster(false, List.of(a, b, c)));
        UsedDraw draw = UsedDraws.number(1, List.of(a, b), List.of(c));
        usedDraws.add(draw);

        assertRejectedWith(() -> delete.delete(moderator, draw.id()), "COMMUNITY_DEACTIVATED");
        assertRejectedWith(() -> delete.delete(administrator, draw.id()), "COMMUNITY_DEACTIVATED");
        assertThat(usedDraws.stored).containsKey(draw.id());
    }
}
