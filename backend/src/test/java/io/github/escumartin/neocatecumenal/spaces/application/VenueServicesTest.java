package io.github.escumartin.neocatecumenal.spaces.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingCounter;
import io.github.escumartin.neocatecumenal.spaces.application.service.CreateVenueService;
import io.github.escumartin.neocatecumenal.spaces.application.service.DeactivateVenueService;
import io.github.escumartin.neocatecumenal.spaces.application.service.ListVenuesService;
import io.github.escumartin.neocatecumenal.spaces.application.service.PurgeExpiredVenueBookingsService;
import io.github.escumartin.neocatecumenal.spaces.application.service.RenameVenueService;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.ActorRole;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.SpacesForbidden;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueHasActiveBookings;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNameTaken;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNotFound;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VenueServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));

    private final InMemoryVenues venues = new InMemoryVenues();
    private final InMemoryVenueBookings bookings = new InMemoryVenueBookings();
    private final FakeVenueCounter counter = new FakeVenueCounter();
    private final Actor admin = actor(ActorRole.ADMINISTRATOR);
    private final Actor moderator = actor(ActorRole.MODERATOR);

    private CreateVenueService create;
    private RenameVenueService rename;
    private DeactivateVenueService deactivate;
    private ListVenuesService list;

    private static Actor actor(ActorRole role) {
        return new Actor(new UserId(UUID.randomUUID()), role, new CommunityId(UUID.randomUUID()));
    }

    @BeforeEach
    void setUp() {
        create = new CreateVenueService(venues);
        rename = new RenameVenueService(venues);
        deactivate = new DeactivateVenueService(venues, counter, CLOCK);
        list = new ListVenuesService(venues);
    }

    @Test
    void anAdministratorCreatesAndStoresAnActiveVenue() {
        Venue created = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        assertThat(venues.stored.get(created.id()).active()).isTrue();
        assertThat(venues.stored.get(created.id()).kind()).isEqualTo(VenueKind.HOTEL);
    }

    @Test
    void aNonAdministratorCannotCreateAVenue() {
        assertThatThrownBy(() -> create.create(moderator, VenueKind.HOTEL, new VenueName("Sea view")))
                .isInstanceOf(SpacesForbidden.class);
        assertThat(venues.stored).isEmpty();
    }

    @Test
    void theNameMustBeUniqueAmongActiveVenuesOfTheSameKindIgnoringCase() {
        create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        assertThatThrownBy(() -> create.create(admin, VenueKind.HOTEL, new VenueName("SEA VIEW")))
                .isInstanceOf(VenueNameTaken.class);
        assertThat(venues.stored).hasSize(1);
    }

    @Test
    void theSameNameIsAllowedInAnotherKind() {
        create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        create.create(admin, VenueKind.RESTAURANT, new VenueName("Sea view"));

        assertThat(venues.stored).hasSize(2);
    }

    @Test
    void theNameOfADeactivatedVenueCanBeReused() {
        Venue first = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));
        deactivate.deactivate(admin, first.id());

        create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        assertThat(venues.stored).hasSize(2);
    }

    @Test
    void anAdministratorRenamesAVenue() {
        Venue created = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        Venue renamed = rename.rename(admin, created.id(), new VenueName("Harbour inn"));

        assertThat(renamed.name()).isEqualTo(new VenueName("Harbour inn"));
        assertThat(venues.stored.get(created.id()).name()).isEqualTo(new VenueName("Harbour inn"));
    }

    @Test
    void renamingOnlyChangingTheCaseIsAllowed() {
        Venue created = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        rename.rename(admin, created.id(), new VenueName("SEA VIEW"));

        assertThat(venues.stored.get(created.id()).name()).isEqualTo(new VenueName("SEA VIEW"));
    }

    @Test
    void renamingToTheNameOfAnotherActiveVenueOfTheSameKindIsRefused() {
        create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));
        Venue other = create.create(admin, VenueKind.HOTEL, new VenueName("Harbour inn"));

        assertThatThrownBy(() -> rename.rename(admin, other.id(), new VenueName("sea view")))
                .isInstanceOf(VenueNameTaken.class);
        assertThat(venues.stored.get(other.id()).name()).isEqualTo(new VenueName("Harbour inn"));
    }

    @Test
    void renamingAnUnknownVenueIsNotFound() {
        assertThatThrownBy(() -> rename.rename(admin, new VenueId(UUID.randomUUID()), new VenueName("Sea view")))
                .isInstanceOf(VenueNotFound.class);
    }

    @Test
    void aNonAdministratorCannotRename() {
        Venue created = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        assertThatThrownBy(() -> rename.rename(moderator, created.id(), new VenueName("Harbour inn")))
                .isInstanceOf(SpacesForbidden.class);
    }

    @Test
    void deactivationCountsTheFutureBookingsFromTodayAndLocksTheVenue() {
        Venue created = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        deactivate.deactivate(admin, created.id());

        assertThat(venues.stored.get(created.id()).active()).isFalse();
        assertThat(venues.lockedForUpdate).containsExactly(created.id());
        assertThat(counter.asked).containsExactly(created.id());
        assertThat(counter.todaySeen).containsExactly(LocalDate.of(2030, 5, 10));
    }

    @Test
    void deactivationIsRefusedWithActiveFutureBookings() {
        Venue created = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));
        counter.count = 2;

        assertThatThrownBy(() -> deactivate.deactivate(admin, created.id()))
                .isInstanceOfSatisfying(VenueHasActiveBookings.class,
                        failure -> assertThat(failure.count()).isEqualTo(2));
        assertThat(venues.stored.get(created.id()).active()).isTrue();
    }

    @Test
    void deactivatingAnUnknownVenueIsNotFound() {
        assertThatThrownBy(() -> deactivate.deactivate(admin, new VenueId(UUID.randomUUID())))
                .isInstanceOf(VenueNotFound.class);
    }

    @Test
    void aNonAdministratorCannotDeactivate() {
        Venue created = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));

        assertThatThrownBy(() -> deactivate.deactivate(moderator, created.id()))
                .isInstanceOf(SpacesForbidden.class);
        assertThat(counter.asked).isEmpty();
    }

    @Test
    void listingReturnsOnlyActiveVenues() {
        Venue kept = create.create(admin, VenueKind.HOTEL, new VenueName("Sea view"));
        Venue dropped = create.create(admin, VenueKind.RESTAURANT, new VenueName("Old mill"));
        deactivate.deactivate(admin, dropped.id());

        assertThat(list.list()).extracting(Venue::id).containsExactly(kept.id());
    }

    @Test
    void purgingDeletesVenueBookingsEndedMoreThanAYearAgo() {
        LocalDate today = LocalDate.of(2030, 5, 10);
        VenueId venue = new VenueId(UUID.randomUUID());
        CommunityId community = new CommunityId(UUID.randomUUID());
        VenueBooking old = bookings.save(VenueBooking.restore(new VenueBookingId(UUID.randomUUID()), venue, community,
                new EventId(UUID.randomUUID()), today.minusYears(1).minusDays(3).atStartOfDay(), today.minusYears(1).minusDays(2),
                VenueBookingStatus.CONFIRMED));
        VenueBooking recent = bookings.save(VenueBooking.restore(new VenueBookingId(UUID.randomUUID()), venue,
                community, new EventId(UUID.randomUUID()), today.minusMonths(2).atStartOfDay(), today.minusMonths(2),
                VenueBookingStatus.CONFIRMED));

        new PurgeExpiredVenueBookingsService(bookings, CLOCK).purge();

        assertThat(bookings.stored).doesNotContainKey(old.id()).containsKey(recent.id());
    }

    static final class FakeVenueCounter implements VenueBookingCounter {

        int count;
        final List<VenueId> asked = new ArrayList<>();
        final List<LocalDate> todaySeen = new ArrayList<>();

        @Override
        public int activeFutureBookings(VenueId venueId, LocalDate today) {
            asked.add(venueId);
            todaySeen.add(today);
            return count;
        }
    }
}
