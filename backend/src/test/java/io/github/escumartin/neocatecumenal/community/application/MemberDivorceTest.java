package io.github.escumartin.neocatecumenal.community.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.community.application.service.DeleteMemberService;
import io.github.escumartin.neocatecumenal.community.application.service.TransferMemberService;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.ActorRole;
import io.github.escumartin.neocatecumenal.community.domain.Community;
import io.github.escumartin.neocatecumenal.community.domain.CommunityId;
import io.github.escumartin.neocatecumenal.community.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.community.domain.CommunityStatus;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import io.github.escumartin.neocatecumenal.community.domain.PersonName;
import io.github.escumartin.neocatecumenal.community.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MemberDivorceTest {

    private static final Instant NOW = Instant.parse("2026-11-25T10:00:00Z");

    private final InMemoryCommunities communities = new InMemoryCommunities();
    private final FakeMembers members = new FakeMembers();
    private final FakeUserDirectory users = new FakeUserDirectory();
    private final DeleteMemberService delete = new DeleteMemberService(communities, members, users,
            new InMemoryErasures(), Clock.fixed(NOW, ZoneOffset.UTC), new RecordingCommunityEvents());
    private final TransferMemberService transfer = new TransferMemberService(communities, members, users,
            new RecordingCommunityEvents());
    private final Community home = community(CommunityStatus.ACTIVE);
    private final Community other = community(CommunityStatus.ACTIVE);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, home.id());

    MemberDivorceTest() {
        members.log = communities.events;
    }

    private Community community(CommunityStatus status) {
        return communities.add(Community.restore(new CommunityId(UUID.randomUUID()),
                new CommunityNumber(communities.stored.size() + 1), Optional.empty(), status, Optional.empty()));
    }

    private Member[] marriedPairIn(Community community) {
        MemberId firstId = new MemberId(UUID.randomUUID());
        MemberId secondId = new MemberId(UUID.randomUUID());
        Member first = members.add(Member.restore(firstId, community.id(), PersonName.of("Ana", "Perez"), Map.of(),
                List.of(), Optional.empty(), Optional.of(secondId)));
        Member second = members.add(Member.restore(secondId, community.id(), PersonName.of("Luis", "Garcia"),
                Map.of(), List.of(), Optional.empty(), Optional.of(firstId)));
        return new Member[] {first, second};
    }

    @Test
    void deletingAMarriedMemberLeavesTheSpouseSingle() {
        Member[] pair = marriedPairIn(home);

        delete.delete(administrator, pair[0].id());

        assertThat(members.stored).doesNotContainKey(pair[0].id());
        assertThat(members.stored.get(pair[1].id()).spouse()).isEmpty();
    }

    @Test
    void deletingLocksBothMembersInIdOrder() {
        Member[] pair = marriedPairIn(home);
        List<MemberId> ascending = List.of(pair[0].id(), pair[1].id()).stream()
                .sorted(Comparator.comparing(MemberId::value)).toList();

        delete.delete(administrator, pair[0].id());

        assertThat(members.lockedIds).containsExactlyElementsOf(ascending);
    }

    @Test
    void deletingASingleMemberLocksOnlyThatMember() {
        Member single = members.add(Member.restore(new MemberId(UUID.randomUUID()), home.id(),
                PersonName.of("Ana", "Perez"), Map.of(), List.of(), Optional.empty()));

        delete.delete(administrator, single.id());

        assertThat(members.lockedIds).containsExactly(single.id());
    }

    @Test
    void deletingAMarriedMemberWorksOnADeactivatedCommunity() {
        Member[] pair = marriedPairIn(home);
        communities.stored.put(home.id(), Community.restore(home.id(), home.number(), Optional.empty(),
                CommunityStatus.DEACTIVATED, Optional.empty()));

        delete.delete(administrator, pair[1].id());

        assertThat(members.stored).doesNotContainKey(pair[1].id());
        assertThat(members.stored.get(pair[0].id()).spouse()).isEmpty();
    }

    @Test
    void transferringAMarriedMemberToAnotherCommunityUndoesTheMarriageOnBothSides() {
        Member[] pair = marriedPairIn(home);

        transfer.transfer(administrator, pair[0].id(), other.id());

        assertThat(members.stored.get(pair[0].id()).communityId()).isEqualTo(other.id());
        assertThat(members.stored.get(pair[0].id()).spouse()).isEmpty();
        assertThat(members.stored.get(pair[1].id()).spouse()).isEmpty();
    }

    @Test
    void transferringLocksBothMembersInIdOrder() {
        Member[] pair = marriedPairIn(home);
        List<MemberId> ascending = List.of(pair[0].id(), pair[1].id()).stream()
                .sorted(Comparator.comparing(MemberId::value)).toList();

        transfer.transfer(administrator, pair[1].id(), other.id());

        assertThat(members.lockedIds).containsExactlyElementsOf(ascending);
    }

    @Test
    void transferringToTheSameCommunityKeepsTheMarriage() {
        Member[] pair = marriedPairIn(home);

        transfer.transfer(administrator, pair[0].id(), home.id());

        assertThat(members.stored.get(pair[0].id()).spouse()).contains(pair[1].id());
        assertThat(members.stored.get(pair[1].id()).spouse()).contains(pair[0].id());
        assertThat(communities.events).doesNotContain("member-save");
    }
}
