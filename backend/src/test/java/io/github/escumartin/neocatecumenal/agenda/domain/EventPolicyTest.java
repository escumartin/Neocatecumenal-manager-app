package io.github.escumartin.neocatecumenal.agenda.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventPolicyTest {

    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final CommunityId OTHER = new CommunityId(UUID.randomUUID());

    private static Actor actor(ActorRole role) {
        return new Actor(new UserId(UUID.randomUUID()), role, OWN);
    }

    @Test
    void registeredUserIsForbiddenWithoutRequestedCommunity() {
        assertThatThrownBy(() -> EventPolicy.actingCommunity(actor(ActorRole.REGISTERED), null))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void registeredUserIsForbiddenEvenForTheirOwnCommunity() {
        assertThatThrownBy(() -> EventPolicy.actingCommunity(actor(ActorRole.REGISTERED), OWN))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void moderatorActsForTheirCommunityWhenNoneIsRequested() {
        assertThat(EventPolicy.actingCommunity(actor(ActorRole.MODERATOR), null)).isEqualTo(OWN);
    }

    @Test
    void moderatorActsForTheirCommunityWhenRequestingIt() {
        assertThat(EventPolicy.actingCommunity(actor(ActorRole.MODERATOR), OWN)).isEqualTo(OWN);
    }

    @Test
    void moderatorIsForbiddenFromActingForAnotherCommunity() {
        assertThatThrownBy(() -> EventPolicy.actingCommunity(actor(ActorRole.MODERATOR), OTHER))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void administratorActsForTheRequestedCommunity() {
        assertThat(EventPolicy.actingCommunity(actor(ActorRole.ADMINISTRATOR), OTHER)).isEqualTo(OTHER);
    }

    @Test
    void administratorMustChooseACommunity() {
        assertThatThrownBy(() -> EventPolicy.actingCommunity(actor(ActorRole.ADMINISTRATOR), null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class, exception -> {
                    assertThat(exception.field()).isEqualTo("communityId");
                    assertThat(exception.code()).isEqualTo("COMMUNITY_REQUIRED");
                });
    }

    @Test
    void moderatorCanAccessTheirOwnCommunity() {
        assertThatCode(() -> EventPolicy.requireAccessTo(actor(ActorRole.MODERATOR), OWN)).doesNotThrowAnyException();
    }

    @Test
    void moderatorIsForbiddenFromAnotherCommunity() {
        assertThatThrownBy(() -> EventPolicy.requireAccessTo(actor(ActorRole.MODERATOR), OTHER))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void administratorCanAccessAnyCommunity() {
        assertThatCode(() -> EventPolicy.requireAccessTo(actor(ActorRole.ADMINISTRATOR), OTHER))
                .doesNotThrowAnyException();
    }

    @Test
    void registeredUserIsForbiddenFromAnyCommunity() {
        assertThatThrownBy(() -> EventPolicy.requireAccessTo(actor(ActorRole.REGISTERED), OWN))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void registeredUserIsNotStaff() {
        assertThatThrownBy(() -> EventPolicy.requireStaff(actor(ActorRole.REGISTERED)))
                .isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void moderatorAndAdministratorAreStaff() {
        assertThatCode(() -> EventPolicy.requireStaff(actor(ActorRole.MODERATOR))).doesNotThrowAnyException();
        assertThatCode(() -> EventPolicy.requireStaff(actor(ActorRole.ADMINISTRATOR))).doesNotThrowAnyException();
    }

    @Test
    void canSeeCommunityIsTrueForTheOwnCommunityOfAModeratorAndAnyForAnAdministrator() {
        assertThat(EventPolicy.canSee(actor(ActorRole.MODERATOR), OWN)).isTrue();
        assertThat(EventPolicy.canSee(actor(ActorRole.ADMINISTRATOR), OTHER)).isTrue();
    }

    @Test
    void canSeeCommunityIsFalseForAnotherCommunityOfAModeratorAndForARegisteredUser() {
        assertThat(EventPolicy.canSee(actor(ActorRole.MODERATOR), OTHER)).isFalse();
        assertThat(EventPolicy.canSee(actor(ActorRole.REGISTERED), OWN)).isFalse();
    }

    private static final Actor REGISTERED = actor(ActorRole.REGISTERED);
    private static final Actor MODERATOR = actor(ActorRole.MODERATOR);
    private static final Actor ADMINISTRATOR = actor(ActorRole.ADMINISTRATOR);
    private static final Actor FOREIGN_MODERATOR = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR,
            OTHER);
    private static final Actor FOREIGN_REGISTERED = new Actor(new UserId(UUID.randomUUID()), ActorRole.REGISTERED,
            OTHER);

    private static Event ownWord() {
        return event(EventType.WORD, OWN, new WordContent(new Readings("Psalm 1"), null));
    }

    private static Event eucharistOf(CommunityId holder, java.util.Set<CommunityId> participants) {
        return event(EventType.EUCHARIST, holder, new EucharistContent(participants, holder));
    }

    private static Event event(EventType type, CommunityId owner, EventContent content) {
        return Event.restore(new EventId(UUID.randomUUID()), type, owner, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(java.time.LocalDate.of(2030, 5, 13),
                        new TimeSlot(java.time.LocalTime.of(19, 0), java.time.LocalTime.of(20, 0))),
                new EventPlace.NoPlace(), content, null, null, java.time.Instant.parse("2030-05-01T08:00:00Z"), 0L);
    }

    @Test
    void everyRoleSeesTheEventsOfTheirOwnCommunity() {
        Event event = ownWord();

        assertThat(EventPolicy.canSee(REGISTERED, event)).isTrue();
        assertThat(EventPolicy.canSee(MODERATOR, event)).isTrue();
        assertThat(EventPolicy.canSee(ADMINISTRATOR, event)).isTrue();
    }

    @Test
    void nobodySeesTheEventsOfAnotherCommunityExceptAdministrators() {
        Event event = ownWord();

        assertThat(EventPolicy.canSee(FOREIGN_REGISTERED, event)).isFalse();
        assertThat(EventPolicy.canSee(FOREIGN_MODERATOR, event)).isFalse();
    }

    @Test
    void aParticipantCommunitySeesAnEucharistOfAnotherHolder() {
        Event event = eucharistOf(OTHER, java.util.Set.of(OTHER, OWN));

        assertThat(EventPolicy.canSee(REGISTERED, event)).isTrue();
        assertThat(EventPolicy.canSee(MODERATOR, event)).isTrue();
    }

    @Test
    void aWordOfAnotherCommunityIsNotVisibleEvenIfSomeoneParticipates() {
        Event event = event(EventType.WORD, OTHER, new WordContent(new Readings("Psalm 1"), null));

        assertThat(EventPolicy.canSee(MODERATOR, event)).isFalse();
    }

    @Test
    void onlyTheOwnerModeratorAndParticipantModeratorsAndAdministratorsManage() {
        Event own = ownWord();
        Event shared = eucharistOf(OTHER, java.util.Set.of(OTHER, OWN));

        assertThat(EventPolicy.canManage(REGISTERED, own)).isFalse();
        assertThat(EventPolicy.canManage(MODERATOR, own)).isTrue();
        assertThat(EventPolicy.canManage(ADMINISTRATOR, own)).isTrue();
        assertThat(EventPolicy.canManage(FOREIGN_MODERATOR, own)).isFalse();
        assertThat(EventPolicy.canManage(MODERATOR, shared)).isTrue();
        assertThat(EventPolicy.canManage(REGISTERED, shared)).isFalse();
    }

    @Test
    void requireCanViewIsNotFoundForWhoCannotSeeTheEvent() {
        assertThatThrownBy(() -> EventPolicy.requireCanView(FOREIGN_MODERATOR, ownWord()))
                .isInstanceOf(EventNotFound.class);
        assertThatThrownBy(() -> EventPolicy.requireCanView(FOREIGN_REGISTERED, ownWord()))
                .isInstanceOf(EventNotFound.class);
        assertThatCode(() -> EventPolicy.requireCanView(REGISTERED, ownWord())).doesNotThrowAnyException();
    }

    @Test
    void requireCanManageIsForbiddenForWhoSeesButCannotManageAndNotFoundForWhoCannotSee() {
        assertThatThrownBy(() -> EventPolicy.requireCanManage(REGISTERED, ownWord()))
                .isInstanceOf(AgendaForbidden.class);
        assertThatThrownBy(() -> EventPolicy.requireCanManage(FOREIGN_MODERATOR, ownWord()))
                .isInstanceOf(EventNotFound.class);
        assertThatCode(() -> EventPolicy.requireCanManage(MODERATOR, ownWord())).doesNotThrowAnyException();
        assertThatCode(() -> EventPolicy.requireCanManage(ADMINISTRATOR, ownWord())).doesNotThrowAnyException();
    }

    @Test
    void requireCanCreateAllowsModeratorsForTheirCommunityAndAdministratorsForAny() {
        assertThatCode(() -> EventPolicy.requireCanCreate(MODERATOR, OWN)).doesNotThrowAnyException();
        assertThatCode(() -> EventPolicy.requireCanCreate(ADMINISTRATOR, OTHER)).doesNotThrowAnyException();
        assertThatThrownBy(() -> EventPolicy.requireCanCreate(MODERATOR, OTHER)).isInstanceOf(AgendaForbidden.class);
        assertThatThrownBy(() -> EventPolicy.requireCanCreate(REGISTERED, OWN)).isInstanceOf(AgendaForbidden.class);
    }

    @Test
    void anAdministratorWithoutAChosenCommunityIsAskedForOne() {
        assertThatThrownBy(() -> EventPolicy.actingCommunity(ADMINISTRATOR, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("COMMUNITY_REQUIRED"));
    }

    @Test
    void listingScopeIsTheOwnCommunityOfRegisteredUsersAndModeratorsAndTheChosenOneOfAdministrators() {
        assertThat(EventPolicy.listingCommunity(REGISTERED, null)).isEqualTo(OWN);
        assertThat(EventPolicy.listingCommunity(MODERATOR, null)).isEqualTo(OWN);
        assertThat(EventPolicy.listingCommunity(ADMINISTRATOR, OTHER)).isEqualTo(OTHER);
        assertThatThrownBy(() -> EventPolicy.listingCommunity(ADMINISTRATOR, null))
                .isInstanceOfSatisfying(AgendaFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("COMMUNITY_REQUIRED"));
    }

    @Test
    void registeredUsersAndModeratorsCannotListAnotherCommunity() {
        assertThatThrownBy(() -> EventPolicy.listingCommunity(REGISTERED, OTHER)).isInstanceOf(AgendaForbidden.class);
        assertThatThrownBy(() -> EventPolicy.listingCommunity(MODERATOR, OTHER)).isInstanceOf(AgendaForbidden.class);
        assertThat(EventPolicy.listingCommunity(MODERATOR, OWN)).isEqualTo(OWN);
    }
}
