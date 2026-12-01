package io.github.escumartin.neocatecumenal.groups.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.groups.application.port.in.MemberUsedDrawView;
import io.github.escumartin.neocatecumenal.groups.application.port.out.CommunityRosters.Roster;
import io.github.escumartin.neocatecumenal.groups.application.service.ListMemberUsedDrawsService;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMembers;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.Requesters;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.groups.domain.UsedDraws;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ListMemberUsedDrawsServiceTest {

    private final FakeCommunityRosters rosters = new FakeCommunityRosters();
    private final FakeUsedDraws usedDraws = new FakeUsedDraws();
    private final ListMemberUsedDrawsService service = new ListMemberUsedDrawsService(rosters, usedDraws);
    private final UUID community = UsedDraws.COMMUNITY;
    private final GroupMember a = GroupMembers.member("A", "One");
    private final GroupMember b = GroupMembers.member("B", "Two");
    private final GroupMember c = GroupMembers.member("C", "Three");
    private final GroupMember d = GroupMembers.member("D", "Four");
    private final Requester moderator = Requesters.of(RequesterRole.MODERATOR, community);

    private void rosterOf(boolean active, GroupMember... members) {
        rosters.put(community, new Roster(active, List.of(members)));
        for (GroupMember member : members) {
            rosters.communityByMember.put(member.id().value(), community);
        }
    }

    private static void assertForbiddenWith(Runnable action, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(GroupsDomainException.class,
                e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void drawsOfTheMemberAreListedNewestFirstWithDateGroupAndCompanions() {
        rosterOf(true, a, b, c, d);
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c, d)));
        usedDraws.add(UsedDraws.number(2, List.of(c, d), List.of(a, b)));
        usedDraws.add(UsedDraws.number(3, List.of(a, c), List.of(b, d)));

        List<MemberUsedDrawView> draws = service.list(moderator, a.id().value());

        assertThat(draws).extracting(MemberUsedDrawView::markedAt).containsExactly(UsedDraws.START.plusSeconds(3),
                UsedDraws.START.plusSeconds(2), UsedDraws.START.plusSeconds(1));
        assertThat(draws).extracting(MemberUsedDrawView::groupNumber).containsExactly(1, 2, 1);
        assertThat(draws.get(0).companions()).containsExactly(c);
        assertThat(draws.get(1).companions()).containsExactly(b);
    }

    @Test
    void companionsCarryTheirCurrentNames() {
        GroupMember renamed = new GroupMember(b.id(), "Renamed", b.surnames(), b.spouse());
        rosterOf(true, a, renamed, c, d);
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c, d)));

        List<MemberUsedDrawView> draws = service.list(moderator, a.id().value());

        assertThat(draws.getFirst().companions()).extracting(GroupMember::givenName).containsExactly("Renamed");
    }

    @Test
    void companionsNoLongerInTheCommunityAreNotShown() {
        rosterOf(true, a, b, c);
        usedDraws.add(UsedDraws.number(1, List.of(a, b, d), List.of(c)));

        List<MemberUsedDrawView> draws = service.list(moderator, a.id().value());

        assertThat(draws.getFirst().companions()).containsExactly(b);
    }

    @Test
    void drawsWithoutTheMemberAreNotListed() {
        rosterOf(true, a, b, c, d);
        usedDraws.add(UsedDraws.number(1, List.of(b, c), List.of(d)));

        assertThat(service.list(moderator, a.id().value())).isEmpty();
    }

    @Test
    void atMostSixtyDrawsAreReturned() {
        rosterOf(true, a, b, c);
        IntStream.rangeClosed(1, 70).forEach(order -> usedDraws.add(UsedDraws.number(order, List.of(a, b),
                List.of(c))));

        assertThat(service.list(moderator, a.id().value())).hasSize(60);
    }

    @Test
    void anAdministratorExportsAnyCommunity() {
        rosterOf(true, a, b, c);
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c)));

        assertThat(service.list(Requesters.of(RequesterRole.ADMINISTRATOR, UUID.randomUUID()), a.id().value()))
                .hasSize(1);
    }

    @Test
    void aRegisteredUserIsForbidden() {
        rosterOf(true, a, b, c);

        assertForbiddenWith(() -> service.list(Requesters.of(RequesterRole.REGISTERED, community), a.id().value()),
                "FORBIDDEN");
    }

    @Test
    void aModeratorOfAnotherCommunityGetsNotFound() {
        rosterOf(true, a, b, c);

        assertForbiddenWith(() -> service.list(Requesters.of(RequesterRole.MODERATOR, UUID.randomUUID()),
                a.id().value()), "NOT_FOUND");
    }

    @Test
    void anUnknownMemberGetsNotFound() {
        rosterOf(true, a, b, c);

        assertForbiddenWith(() -> service.list(moderator, UUID.randomUUID()), "NOT_FOUND");
    }

    @Test
    void aDeactivatedCommunityRejectsTheModeratorButNotTheAdministrator() {
        rosterOf(false, a, b, c);
        usedDraws.add(UsedDraws.number(1, List.of(a, b), List.of(c)));

        assertForbiddenWith(() -> service.list(moderator, a.id().value()), "COMMUNITY_DEACTIVATED");
        assertThat(service.list(Requesters.of(RequesterRole.ADMINISTRATOR, community), a.id().value())).hasSize(1);
    }
}
