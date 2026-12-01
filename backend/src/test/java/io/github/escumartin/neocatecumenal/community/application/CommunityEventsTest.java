package io.github.escumartin.neocatecumenal.community.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.community.MemberDeleted;
import io.github.escumartin.neocatecumenal.community.MemberTransferred;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CommunityEventsTest {

    private static final Instant NOW = Instant.parse("2026-11-25T10:00:00Z");

    private final InMemoryCommunities communities = new InMemoryCommunities();
    private final FakeMembers members = new FakeMembers();
    private final FakeUserDirectory users = new FakeUserDirectory();
    private final RecordingCommunityEvents events = new RecordingCommunityEvents();
    private final DeleteMemberService delete = new DeleteMemberService(communities, members, users,
            new InMemoryErasures(), Clock.fixed(NOW, ZoneOffset.UTC), events);
    private final TransferMemberService transfer = new TransferMemberService(communities, members, users, events);
    private final Community home = community();
    private final Community other = community();
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, home.id());

    CommunityEventsTest() {
        members.log = communities.events;
        events.log = communities.events;
    }

    private Community community() {
        return communities.add(Community.restore(new CommunityId(UUID.randomUUID()),
                new CommunityNumber(communities.stored.size() + 1), Optional.empty(), CommunityStatus.ACTIVE,
                Optional.empty()));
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
    void deletingAMemberPublishesMemberDeletedWithOnlyIds() {
        Member[] pair = marriedPairIn(home);

        delete.delete(administrator, pair[0].id());

        assertThat(events.published).containsExactly(new MemberDeleted(pair[0].id().value(), home.id().value()));
    }

    @Test
    void memberDeletedIsPublishedAfterTheMarriageIsUndoneAndTheMemberRemoved() {
        Member[] pair = marriedPairIn(home);

        delete.delete(administrator, pair[0].id());

        assertThat(communities.events).containsSubsequence("member-save", "member-delete", "event");
        assertThat(communities.events).endsWith("event");
    }

    @Test
    void aFailingConsumerFailsTheWholeDeletion() {
        Member[] pair = marriedPairIn(home);
        events.failure = new IllegalStateException("consumer failed");

        assertThatThrownBy(() -> delete.delete(administrator, pair[0].id()))
                .isInstanceOf(IllegalStateException.class).hasMessage("consumer failed");
    }

    @Test
    void aRejectedDeletionPublishesNothing() {
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, home.id());
        Member[] pair = marriedPairIn(home);

        assertThatThrownBy(() -> delete.delete(registered, pair[0].id())).isInstanceOf(RuntimeException.class);

        assertThat(events.published).isEmpty();
    }

    @Test
    void transferringToAnotherCommunityPublishesMemberTransferred() {
        Member[] pair = marriedPairIn(home);

        transfer.transfer(administrator, pair[0].id(), other.id());

        assertThat(events.published).containsExactly(
                new MemberTransferred(pair[0].id().value(), home.id().value(), other.id().value()));
    }

    @Test
    void transferringToTheSameCommunityPublishesNothing() {
        Member[] pair = marriedPairIn(home);

        transfer.transfer(administrator, pair[0].id(), home.id());

        assertThat(events.published).isEmpty();
    }

    @Test
    void aFailingConsumerFailsTheWholeTransfer() {
        Member[] pair = marriedPairIn(home);
        events.failure = new IllegalStateException("consumer failed");

        assertThatThrownBy(() -> transfer.transfer(administrator, pair[0].id(), other.id()))
                .isInstanceOf(IllegalStateException.class).hasMessage("consumer failed");
    }

    @Test
    void theEventsCarryNoNames() {
        assertThat(MemberDeleted.class.getRecordComponents()).extracting(component -> (Object) component.getType())
                .containsOnly(UUID.class);
        assertThat(MemberTransferred.class.getRecordComponents()).extracting(component -> (Object) component.getType())
                .containsOnly(UUID.class);
    }
}
