package io.github.escumartin.neocatecumenal.community.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MarriageTest {

    private static final CommunityId HOME = new CommunityId(UUID.randomUUID());
    private static final CommunityId AWAY = new CommunityId(UUID.randomUUID());

    private final Community active = community(HOME, CommunityStatus.ACTIVE);
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, HOME);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, AWAY);

    private static Community community(CommunityId id, CommunityStatus status) {
        return Community.restore(id, new CommunityNumber(2), Optional.empty(), status, Optional.empty());
    }

    private static Member single(CommunityId community) {
        return Member.restore(new MemberId(UUID.randomUUID()), community, PersonName.of("Ana", "Pérez"), Map.of(),
                List.of(), Optional.empty());
    }

    private static Member marriedTo(CommunityId community, Member other) {
        return Member.restore(new MemberId(UUID.randomUUID()), community, PersonName.of("Eva", "Ruiz"), Map.of(),
                List.of(), Optional.empty(), Optional.of(other.id()));
    }

    private static void assertRule(Runnable action, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(CommunityDomainException.class,
                e -> assertThat(e.code()).isEqualTo(code));
    }

    private static void assertFieldRule(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(CommunityFieldInvalid.class, e -> {
            assertThat(e.field()).isEqualTo(field);
            assertThat(e.code()).isEqualTo(code);
        });
    }

    @Test
    void registeringLinksBothMembersToEachOther() {
        Member first = single(HOME);
        Member second = single(HOME);

        Marriage.register(moderator, active, first, Optional.of(second));

        assertThat(first.spouse()).contains(second.id());
        assertThat(second.spouse()).contains(first.id());
    }

    @Test
    void anAdministratorRegistersAMarriageInAnyCommunity() {
        Member first = single(HOME);
        Member second = single(HOME);

        Marriage.register(administrator, active, first, Optional.of(second));

        assertThat(first.spouse()).contains(second.id());
    }

    @Test
    void aRegisteredUserCannotRegisterEvenOnThemselves() {
        Member first = single(HOME);
        Member second = single(HOME);
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, HOME);

        assertRule(() -> Marriage.register(registered, active, first, Optional.of(second)), "FORBIDDEN");
        assertThat(first.spouse()).isEmpty();
    }

    @Test
    void aModeratorOfAnotherCommunityCannotRegister() {
        Member first = single(HOME);
        Member second = single(HOME);
        Actor foreign = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, AWAY);

        assertRule(() -> Marriage.register(foreign, active, first, Optional.of(second)), "FORBIDDEN");
    }

    @ParameterizedTest
    @EnumSource(value = ActorRole.class, names = {"MODERATOR", "ADMINISTRATOR"})
    void aDeactivatedCommunityRejectsRegistrationForEveryRole(ActorRole role) {
        Member first = single(HOME);
        Member second = single(HOME);
        Actor actor = new Actor(new UserId(UUID.randomUUID()), role, HOME);

        assertRule(() -> Marriage.register(actor, community(HOME, CommunityStatus.DEACTIVATED), first,
                Optional.of(second)), "COMMUNITY_DEACTIVATED");
        assertThat(first.spouse()).isEmpty();
    }

    @Test
    void aMemberCannotMarryThemselves() {
        Member member = single(HOME);

        assertFieldRule(() -> Marriage.register(moderator, active, member, Optional.of(member)), "spouseId",
                "SPOUSE_IS_SAME_MEMBER");
        assertThat(member.spouse()).isEmpty();
    }

    @Test
    void aMissingSpouseIsNotInTheCommunity() {
        Member member = single(HOME);

        assertFieldRule(() -> Marriage.register(moderator, active, member, Optional.empty()), "spouseId",
                "MEMBER_NOT_IN_COMMUNITY");
    }

    @Test
    void aSpouseOfAnotherCommunityIsReportedLikeAMissingOne() {
        Member member = single(HOME);
        Member foreign = single(AWAY);

        assertFieldRule(() -> Marriage.register(moderator, active, member, Optional.of(foreign)), "spouseId",
                "MEMBER_NOT_IN_COMMUNITY");
        assertThat(foreign.spouse()).isEmpty();
    }

    @Test
    void aMemberWhoIsAlreadyMarriedCannotMarryAgain() {
        Member existing = single(HOME);
        Member married = marriedTo(HOME, existing);
        Member free = single(HOME);

        assertRule(() -> Marriage.register(moderator, active, married, Optional.of(free)), "MEMBER_ALREADY_MARRIED");
        assertThat(free.spouse()).isEmpty();
    }

    @Test
    void aSpouseWhoIsAlreadyMarriedCannotBeMarriedAgain() {
        Member existing = single(HOME);
        Member married = marriedTo(HOME, existing);
        Member free = single(HOME);

        assertRule(() -> Marriage.register(moderator, active, free, Optional.of(married)), "MEMBER_ALREADY_MARRIED");
        assertThat(free.spouse()).isEmpty();
    }

    @Test
    void dissolvingUndoesBothSides() {
        Member first = single(HOME);
        Member second = single(HOME);
        Marriage.register(moderator, active, first, Optional.of(second));

        Marriage.dissolve(moderator, active, first, Optional.of(second));

        assertThat(first.spouse()).isEmpty();
        assertThat(second.spouse()).isEmpty();
    }

    @Test
    void dissolvingASingleMemberFails() {
        Member member = single(HOME);

        assertRule(() -> Marriage.dissolve(moderator, active, member, Optional.empty()), "MEMBER_NOT_MARRIED");
    }

    @Test
    void aRegisteredUserCannotDissolve() {
        Member first = single(HOME);
        Member second = single(HOME);
        Marriage.register(moderator, active, first, Optional.of(second));
        Actor registered = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED, HOME);

        assertRule(() -> Marriage.dissolve(registered, active, first, Optional.of(second)), "FORBIDDEN");
        assertThat(first.spouse()).contains(second.id());
    }

    @ParameterizedTest
    @EnumSource(value = ActorRole.class, names = {"MODERATOR", "ADMINISTRATOR"})
    void aDeactivatedCommunityRejectsDissolvingForEveryRole(ActorRole role) {
        Member first = single(HOME);
        Member second = single(HOME);
        Marriage.register(moderator, active, first, Optional.of(second));
        Actor actor = new Actor(new UserId(UUID.randomUUID()), role, HOME);

        assertRule(() -> Marriage.dissolve(actor, community(HOME, CommunityStatus.DEACTIVATED), first,
                Optional.of(second)), "COMMUNITY_DEACTIVATED");
        assertThat(first.spouse()).contains(second.id());
    }

    @Test
    void divorceLeavesTheMemberSingle() {
        Member first = single(HOME);
        Member second = single(HOME);
        Marriage.register(moderator, active, first, Optional.of(second));

        first.divorce();

        assertThat(first.spouse()).isEmpty();
    }

    @Test
    void divorceOfASingleMemberChangesNothing() {
        Member member = single(HOME);

        member.divorce();

        assertThat(member.spouse()).isEmpty();
    }

    @Test
    void theModelKeepsOnlyWhoIsMarriedToWhom() {
        assertThat(Arrays.stream(Member.class.getDeclaredFields()).map(field -> field.getName()))
                .doesNotContain("sex", "gender", "civilStatus", "maritalStatus", "marriageDate", "weddingDate");
    }

    @Test
    void registeringAMemberOfAnotherCommunityIsAMissingMember() {
        Member foreign = single(AWAY);
        Member free = single(HOME);

        assertThatThrownBy(() -> Marriage.register(moderator, active, foreign, Optional.of(free)))
                .isInstanceOf(MemberNotFound.class);
    }

    @Test
    void dissolvingAMemberOfAnotherCommunityIsAMissingMember() {
        Member foreign = single(AWAY);

        assertThatThrownBy(() -> Marriage.dissolve(administrator, active, foreign, Optional.empty()))
                .isInstanceOf(MemberNotFound.class);
    }

    @Test
    void dissolvingWithACounterpartThatIsNotTheSpouseIsAStaleRequest() {
        Member first = single(HOME);
        Member second = single(HOME);
        Member stranger = single(HOME);
        Marriage.register(moderator, active, first, Optional.of(second));

        assertThatThrownBy(() -> Marriage.dissolve(moderator, active, first, Optional.of(stranger)))
                .isInstanceOf(StaleCounterpart.class);
        assertThat(first.spouse()).contains(second.id());
    }
}
