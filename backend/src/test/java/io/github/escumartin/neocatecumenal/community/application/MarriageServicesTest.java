package io.github.escumartin.neocatecumenal.community.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.community.application.port.in.MemberView;
import io.github.escumartin.neocatecumenal.community.application.service.DissolveMarriageService;
import io.github.escumartin.neocatecumenal.community.application.service.RegisterMarriageService;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.ActorRole;
import io.github.escumartin.neocatecumenal.community.domain.Community;
import io.github.escumartin.neocatecumenal.community.domain.CommunityDomainException;
import io.github.escumartin.neocatecumenal.community.domain.CommunityFieldInvalid;
import io.github.escumartin.neocatecumenal.community.domain.CommunityId;
import io.github.escumartin.neocatecumenal.community.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.community.domain.CommunityStatus;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import io.github.escumartin.neocatecumenal.community.domain.MemberNotFound;
import io.github.escumartin.neocatecumenal.community.domain.PersonName;
import io.github.escumartin.neocatecumenal.community.domain.UserId;
import io.github.escumartin.neocatecumenal.identity.StaleLockOrderException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

class MarriageServicesTest {

    private final InMemoryCommunities communities = new InMemoryCommunities();
    private final FakeMembers members = new FakeMembers();
    private final RegisterMarriageService register = new RegisterMarriageService(communities, members);
    private final DissolveMarriageService dissolve = new DissolveMarriageService(communities, members);
    private final Community home = community(CommunityStatus.ACTIVE);
    private final Community other = community(CommunityStatus.ACTIVE);
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, home.id());
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR,
            other.id());
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Logger root;

    MarriageServicesTest() {
        members.log = communities.events;
    }

    @BeforeEach
    void setUp() {
        root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender.start();
        root.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        root.detachAppender(appender);
        appender.stop();
    }

    private Community community(CommunityStatus status) {
        return communities.add(Community.restore(new CommunityId(UUID.randomUUID()),
                new CommunityNumber(communities.stored.size() + 1), Optional.empty(), status, Optional.empty()));
    }

    private Member single(Community community) {
        return members.add(Member.restore(new MemberId(UUID.randomUUID()), community.id(),
                PersonName.of("Ana", "Perez"), Map.of(), List.of(), Optional.empty()));
    }

    private Member marriedPairIn(Community community) {
        Member first = single(community);
        Member second = single(community);
        members.stored.put(first.id(), Member.restore(first.id(), community.id(), first.name(), Map.of(), List.of(),
                Optional.empty(), Optional.of(second.id())));
        members.stored.put(second.id(), Member.restore(second.id(), community.id(), second.name(), Map.of(),
                List.of(), Optional.empty(), Optional.of(first.id())));
        return members.stored.get(first.id());
    }

    private void deactivate(Community community) {
        communities.stored.put(community.id(), Community.restore(community.id(), community.number(),
                Optional.empty(), CommunityStatus.DEACTIVATED, Optional.empty()));
    }

    private static void assertRule(Runnable action, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(CommunityDomainException.class,
                e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void registeringLocksTheCommunityThenBothMembersInIdOrderAndClearsStaleReferencesBeforeSaving() {
        Member first = single(home);
        Member second = single(home);
        List<MemberId> ascending = List.of(first.id(), second.id()).stream()
                .sorted(Comparator.comparing(MemberId::value)).toList();

        register.register(moderator, first.id(), second.id());

        assertThat(communities.events).containsExactly("lock", "member-lock", "member-lock",
                "member-clear-spouse", "member-clear-spouse", "member-save", "member-save");
        assertThat(members.lockedIds).containsExactlyElementsOf(ascending);
        assertThat(members.clearedIds).containsExactlyInAnyOrder(first.id(), second.id());
    }

    @Test
    void registeringLinksBothMembersAndReturnsTheMemberWithItsSpouse() {
        Member first = single(home);
        Member second = single(home);

        MemberView view = register.register(moderator, first.id(), second.id());

        assertThat(members.stored.get(first.id()).spouse()).contains(second.id());
        assertThat(members.stored.get(second.id()).spouse()).contains(first.id());
        assertThat(view.member().id()).isEqualTo(first.id());
        assertThat(view.spouse()).map(Member::id).contains(second.id());
    }

    @Test
    void anAdministratorRegistersAMarriageInAnyCommunity() {
        Member first = single(home);
        Member second = single(home);

        register.register(administrator, first.id(), second.id());

        assertThat(members.stored.get(first.id()).spouse()).contains(second.id());
    }

    @Test
    void aRegisteredUserIsForbiddenEvenOnThemselves() {
        Member first = single(home);
        Member second = single(home);
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, home.id());

        assertRule(() -> register.register(registered, first.id(), second.id()), "FORBIDDEN");
        assertThat(communities.events).isEmpty();
    }

    @Test
    void aModeratorOfAnotherCommunityDoesNotSeeTheMember() {
        Member first = single(other);
        Member second = single(other);

        assertThatThrownBy(() -> register.register(moderator, first.id(), second.id()))
                .isInstanceOf(MemberNotFound.class);
        assertThat(members.lockedIds).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = ActorRole.class, names = {"MODERATOR", "ADMINISTRATOR"})
    void aDeactivatedCommunityRejectsRegistrationForEveryRoleAndSavesNothing(ActorRole role) {
        Member first = single(home);
        Member second = single(home);
        deactivate(home);
        Actor actor = new Actor(new UserId(UUID.randomUUID()), role, home.id());

        assertRule(() -> register.register(actor, first.id(), second.id()), "COMMUNITY_DEACTIVATED");
        assertThat(communities.events).doesNotContain("member-save");
    }

    @Test
    void aMemberCannotBeMarriedToThemselves() {
        Member member = single(home);

        assertThatThrownBy(() -> register.register(moderator, member.id(), member.id()))
                .isInstanceOfSatisfying(CommunityFieldInvalid.class, e -> {
                    assertThat(e.field()).isEqualTo("spouseId");
                    assertThat(e.code()).isEqualTo("SPOUSE_IS_SAME_MEMBER");
                });
        assertThat(communities.events).doesNotContain("member-save");
    }

    @Test
    void anUnknownSpouseAndASpouseOfAnotherCommunityGiveTheSameAnswer() {
        Member member = single(home);
        Member foreign = single(other);

        for (MemberId spouse : List.of(new MemberId(UUID.randomUUID()), foreign.id())) {
            assertThatThrownBy(() -> register.register(moderator, member.id(), spouse))
                    .isInstanceOfSatisfying(CommunityFieldInvalid.class, e -> {
                        assertThat(e.field()).isEqualTo("spouseId");
                        assertThat(e.code()).isEqualTo("MEMBER_NOT_IN_COMMUNITY");
                    });
        }
        assertThat(communities.events).doesNotContain("member-save");
    }

    @Test
    void aSpouseOfAnotherCommunityOrAnUnknownOneIsNeverLocked() {
        Member member = single(home);
        Member foreign = single(other);

        for (MemberId spouse : List.of(new MemberId(UUID.randomUUID()), foreign.id())) {
            assertThatThrownBy(() -> register.register(moderator, member.id(), spouse))
                    .isInstanceOf(CommunityFieldInvalid.class);
        }
        assertThat(members.lockedIds).containsOnly(member.id());
    }

    @Test
    void aMarriedMemberCannotBeMarriedAgain() {
        Member married = marriedPairIn(home);
        Member free = single(home);

        assertRule(() -> register.register(moderator, married.id(), free.id()), "MEMBER_ALREADY_MARRIED");
        assertRule(() -> register.register(moderator, free.id(), married.id()), "MEMBER_ALREADY_MARRIED");
        assertThat(communities.events).doesNotContain("member-save");
    }

    @Test
    void aMemberWhoChangedCommunityBetweenReadAndLockIsAStaleRequest() {
        Member first = single(home);
        Member second = single(home);
        members.lockResult = Optional.of(Member.restore(first.id(), other.id(), first.name(), Map.of(), List.of(),
                Optional.empty()));

        assertThatThrownBy(() -> register.register(moderator, first.id(), second.id()))
                .isInstanceOf(StaleLockOrderException.class);
        assertThat(communities.events).doesNotContain("member-save");
    }

    @Test
    void dissolvingLocksTheCommunityThenBothMembersInIdOrderAndSingleBothSides() {
        Member first = marriedPairIn(home);
        MemberId spouse = first.spouse().orElseThrow();
        List<MemberId> ascending = List.of(first.id(), spouse).stream()
                .sorted(Comparator.comparing(MemberId::value)).toList();

        dissolve.dissolve(moderator, first.id());

        assertThat(communities.events).containsExactly("lock", "member-lock", "member-lock",
                "member-clear-spouse", "member-clear-spouse", "member-save", "member-save");
        assertThat(members.lockedIds).containsExactlyElementsOf(ascending);
        assertThat(members.stored.get(first.id()).spouse()).isEmpty();
        assertThat(members.stored.get(spouse).spouse()).isEmpty();
    }

    @Test
    void dissolvingASingleMemberFailsWithoutSavingAnything() {
        Member member = single(home);

        assertRule(() -> dissolve.dissolve(moderator, member.id()), "MEMBER_NOT_MARRIED");
        assertThat(communities.events).doesNotContain("member-save");
    }

    @Test
    void aRegisteredUserCannotDissolve() {
        Member first = marriedPairIn(home);
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, home.id());

        assertRule(() -> dissolve.dissolve(registered, first.id()), "FORBIDDEN");
    }

    @ParameterizedTest
    @EnumSource(value = ActorRole.class, names = {"MODERATOR", "ADMINISTRATOR"})
    void aDeactivatedCommunityRejectsDissolvingForEveryRole(ActorRole role) {
        Member first = marriedPairIn(home);
        deactivate(home);
        Actor actor = new Actor(new UserId(UUID.randomUUID()), role, home.id());

        assertRule(() -> dissolve.dissolve(actor, first.id()), "COMMUNITY_DEACTIVATED");
        assertThat(members.stored.get(first.id()).spouse()).isPresent();
    }

    @Test
    void aSpouseChangedBetweenReadAndLockIsAStaleRequest() {
        Member first = marriedPairIn(home);
        members.lockResult = Optional.of(Member.restore(first.id(), home.id(), first.name(), Map.of(), List.of(),
                Optional.empty()));

        assertThatThrownBy(() -> dissolve.dissolve(moderator, first.id()))
                .isInstanceOf(StaleLockOrderException.class);
        assertThat(communities.events).doesNotContain("member-save");
    }

    @Test
    void logsCarryOnlyTheActorAndNeverTheMembersOrTheirNames() {
        Member first = single(home);
        Member second = single(home);

        register.register(moderator, first.id(), second.id());
        dissolve.dissolve(moderator, first.id());

        assertThat(appender.list).hasSize(2).allSatisfy(event -> {
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key).containsExactly("actorId");
            assertThat(event.getFormattedMessage()).doesNotContain(first.id().value().toString(),
                    second.id().value().toString(), "Ana", "Perez");
        });
    }

    @Test
    void bothServicesRunInOneTransaction() throws NoSuchMethodException {
        assertThat(RegisterMarriageService.class.getMethod("register", Actor.class, MemberId.class, MemberId.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
        assertThat(DissolveMarriageService.class.getMethod("dissolve", Actor.class, MemberId.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
    }
}
