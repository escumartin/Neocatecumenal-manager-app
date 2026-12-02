package io.github.escumartin.neocatecumenal.spaces.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class VenueTest {

    private static Actor actor(ActorRole role) {
        return new Actor(new UserId(UUID.randomUUID()), role, new CommunityId(UUID.randomUUID()));
    }

    private static Venue activeHotel() {
        return Venue.create(actor(ActorRole.ADMINISTRATOR), VenueKind.HOTEL, new VenueName("Sea view"));
    }

    @ParameterizedTest
    @EnumSource(VenueKind.class)
    void administratorCreatesAnActiveVenueOfAnyKind(VenueKind kind) {
        Venue venue = Venue.create(actor(ActorRole.ADMINISTRATOR), kind, new VenueName("Sea view"));

        assertThat(venue.id()).isNotNull();
        assertThat(venue.kind()).isEqualTo(kind);
        assertThat(venue.name()).isEqualTo(new VenueName("Sea view"));
        assertThat(venue.active()).isTrue();
    }

    @Test
    void everyCreatedVenueGetsItsOwnId() {
        assertThat(activeHotel().id()).isNotEqualTo(activeHotel().id());
    }

    @ParameterizedTest
    @EnumSource(value = ActorRole.class, names = {"MODERATOR", "REGISTERED"})
    void nonAdministratorsCannotCreateVenues(ActorRole role) {
        assertThatThrownBy(() -> Venue.create(actor(role), VenueKind.HOTEL, new VenueName("Sea view")))
                .isInstanceOf(SpacesForbidden.class);
    }

    @Test
    void restoredVenueKeepsItsState() {
        VenueId id = new VenueId(UUID.randomUUID());

        Venue venue = Venue.restore(id, VenueKind.RESTAURANT, new VenueName("Old mill"), false);

        assertThat(venue.id()).isEqualTo(id);
        assertThat(venue.kind()).isEqualTo(VenueKind.RESTAURANT);
        assertThat(venue.name()).isEqualTo(new VenueName("Old mill"));
        assertThat(venue.active()).isFalse();
    }

    @Test
    void administratorRenamesAnActiveVenueKeepingItsKind() {
        Venue venue = activeHotel();

        venue.rename(actor(ActorRole.ADMINISTRATOR), new VenueName("Harbour inn"));

        assertThat(venue.name()).isEqualTo(new VenueName("Harbour inn"));
        assertThat(venue.kind()).isEqualTo(VenueKind.HOTEL);
    }

    @ParameterizedTest
    @EnumSource(value = ActorRole.class, names = {"MODERATOR", "REGISTERED"})
    void nonAdministratorsCannotRename(ActorRole role) {
        Venue venue = activeHotel();

        assertThatThrownBy(() -> venue.rename(actor(role), new VenueName("Harbour inn")))
                .isInstanceOf(SpacesForbidden.class);
        assertThat(venue.name()).isEqualTo(new VenueName("Sea view"));
    }

    @Test
    void cannotRenameAnInactiveVenue() {
        Venue venue = activeHotel();
        venue.deactivate(actor(ActorRole.ADMINISTRATOR), 0);

        assertThatThrownBy(() -> venue.rename(actor(ActorRole.ADMINISTRATOR), new VenueName("Harbour inn")))
                .isInstanceOf(VenueInactive.class);
    }

    @Test
    void deactivatesWhenThereAreNoActiveFutureBookings() {
        Venue venue = activeHotel();

        venue.deactivate(actor(ActorRole.ADMINISTRATOR), 0);

        assertThat(venue.active()).isFalse();
    }

    @Test
    void refusesToDeactivateWithActiveFutureBookings() {
        Venue venue = activeHotel();

        assertThatThrownBy(() -> venue.deactivate(actor(ActorRole.ADMINISTRATOR), 2))
                .isInstanceOfSatisfying(VenueHasActiveBookings.class,
                        failure -> assertThat(failure.count()).isEqualTo(2));
        assertThat(venue.active()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ActorRole.class, names = {"MODERATOR", "REGISTERED"})
    void nonAdministratorsCannotDeactivate(ActorRole role) {
        Venue venue = activeHotel();

        assertThatThrownBy(() -> venue.deactivate(actor(role), 0)).isInstanceOf(SpacesForbidden.class);
        assertThat(venue.active()).isTrue();
    }

    @Test
    void deactivationIsPermanent() {
        Venue venue = activeHotel();
        venue.deactivate(actor(ActorRole.ADMINISTRATOR), 0);

        assertThatThrownBy(() -> venue.deactivate(actor(ActorRole.ADMINISTRATOR), 0))
                .isInstanceOf(VenueInactive.class);
    }

    @Test
    void requireActiveFailsForAnInactiveVenue() {
        Venue venue = Venue.restore(new VenueId(UUID.randomUUID()), VenueKind.HOTEL, new VenueName("Sea view"), false);

        assertThatThrownBy(venue::requireActive).isInstanceOf(VenueInactive.class);
    }

    @Test
    void aVenueOfAnAllowedKindPassesTheKindCheck() {
        Venue venue = activeHotel();

        venue.requireKindIn(java.util.Set.of(VenueKind.HOTEL, VenueKind.RESTAURANT));
    }

    @Test
    void aVenueOfAnotherKindFailsTheKindCheck() {
        Venue venue = activeHotel();

        assertThatThrownBy(() -> venue.requireKindIn(java.util.Set.of(VenueKind.RESTAURANT)))
                .isInstanceOf(VenueKindNotAllowed.class);
        assertThatThrownBy(() -> venue.requireKindIn(java.util.Set.of())).isInstanceOf(VenueKindNotAllowed.class);
    }
}
