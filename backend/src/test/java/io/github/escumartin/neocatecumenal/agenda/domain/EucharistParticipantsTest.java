package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EucharistParticipantsTest {

    private static final CommunityId FIRST = new CommunityId(UUID.randomUUID());
    private static final CommunityId SECOND = new CommunityId(UUID.randomUUID());
    private static final CommunityId THIRD = new CommunityId(UUID.randomUUID());
    private static final Map<CommunityId, Integer> NUMBERS = Map.of(FIRST, 7, SECOND, 3, THIRD, 12);

    private static Actor moderatorOf(CommunityId community) {
        return new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, community);
    }

    private static Actor administrator() {
        return new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, FIRST);
    }

    private static void assertInvalid(Runnable action, String field, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
    }

    @Test
    void aModeratorCreatingWithAPlaceHoldsTheirOwnCommunity() {
        EucharistContent content = EucharistContent.forCreation(moderatorOf(FIRST), FIRST, Set.of(FIRST, SECOND), null,
                true, NUMBERS);

        assertThat(content.participants()).containsExactlyInAnyOrder(FIRST, SECOND);
        assertThat(content.holder()).isEqualTo(FIRST);
    }

    @Test
    void aModeratorMustIncludeTheirOwnCommunity() {
        assertInvalid(() -> EucharistContent.forCreation(moderatorOf(FIRST), FIRST, Set.of(SECOND), null, true,
                NUMBERS), "participantCommunityIds", "OWN_COMMUNITY_REQUIRED");
    }

    @Test
    void creatingWithoutParticipantsIsRefused() {
        assertInvalid(() -> EucharistContent.forCreation(administrator(), FIRST, Set.of(), null, true, NUMBERS),
                "participantCommunityIds", "PARTICIPANTS_REQUIRED");
    }

    @Test
    void anAdministratorChoosesTheHolderAmongTheParticipants() {
        EucharistContent content = EucharistContent.forCreation(administrator(), FIRST, Set.of(FIRST, SECOND), SECOND,
                true, NUMBERS);

        assertThat(content.holder()).isEqualTo(SECOND);
    }

    @Test
    void anAdministratorWithoutAChosenHolderUsesTheCommunityTheyOperateWith() {
        EucharistContent content = EucharistContent.forCreation(administrator(), FIRST, Set.of(FIRST, SECOND), null,
                true, NUMBERS);

        assertThat(content.holder()).isEqualTo(FIRST);
    }

    @Test
    void theChosenHolderMustParticipate() {
        assertInvalid(() -> EucharistContent.forCreation(administrator(), FIRST, Set.of(FIRST, SECOND), THIRD, true,
                NUMBERS), "bookingCommunityId", "HOLDER_NOT_PARTICIPANT");
    }

    @Test
    void theOperatingCommunityOfAnAdministratorMustParticipateWhenNoHolderIsChosen() {
        assertInvalid(() -> EucharistContent.forCreation(administrator(), FIRST, Set.of(SECOND, THIRD), null, true,
                NUMBERS), "bookingCommunityId", "HOLDER_NOT_PARTICIPANT");
    }

    @Test
    void withoutAPlaceTheHolderIsTheParticipantWithTheLowestCommunityNumber() {
        EucharistContent content = EucharistContent.forCreation(moderatorOf(FIRST), FIRST,
                Set.of(FIRST, SECOND, THIRD), null, false, NUMBERS);

        assertThat(content.holder()).isEqualTo(SECOND);
    }

    @Test
    void aModeratorAddsParticipantsKeepingTheirOwn() {
        EucharistContent content = new EucharistContent(Set.of(FIRST), FIRST);

        EucharistContent changed = content.withParticipants(moderatorOf(FIRST), Set.of(FIRST, SECOND), NUMBERS);

        assertThat(changed.participants()).containsExactlyInAnyOrder(FIRST, SECOND);
        assertThat(changed.holder()).isEqualTo(FIRST);
    }

    @Test
    void aModeratorCannotRemoveTheirOwnCommunity() {
        EucharistContent content = new EucharistContent(Set.of(FIRST, SECOND), SECOND);

        assertInvalid(() -> content.withParticipants(moderatorOf(FIRST), Set.of(SECOND), NUMBERS),
                "participantCommunityIds", "OWN_COMMUNITY_REQUIRED");
    }

    @Test
    void anAdministratorRemovesAnyCommunityButNotAll() {
        EucharistContent content = new EucharistContent(Set.of(FIRST, SECOND), FIRST);

        EucharistContent changed = content.withParticipants(administrator(), Set.of(SECOND), NUMBERS);

        assertThat(changed.participants()).containsExactly(SECOND);
        assertInvalid(() -> content.withParticipants(administrator(), Set.of(), NUMBERS),
                "participantCommunityIds", "PARTICIPANTS_REQUIRED");
    }

    @Test
    void theHolderStaysWhenItRemainsAParticipant() {
        EucharistContent content = new EucharistContent(Set.of(FIRST, SECOND, THIRD), THIRD);

        assertThat(content.withParticipants(administrator(), Set.of(THIRD, FIRST), NUMBERS).holder())
                .isEqualTo(THIRD);
    }

    @Test
    void theHolderPassesToTheLowestNumberedParticipantWhenItIsRemoved() {
        EucharistContent content = new EucharistContent(Set.of(FIRST, SECOND, THIRD), SECOND);

        EucharistContent changed = content.withParticipants(administrator(), Set.of(FIRST, THIRD), NUMBERS);

        assertThat(changed.holder()).isEqualTo(FIRST);
    }

    @Test
    void nextHolderPicksTheLowestNumber() {
        assertThat(EucharistContent.nextHolder(Set.of(FIRST, SECOND, THIRD), NUMBERS)).isEqualTo(SECOND);
        assertThat(EucharistContent.nextHolder(Set.of(FIRST, THIRD), NUMBERS)).isEqualTo(FIRST);
    }
}
