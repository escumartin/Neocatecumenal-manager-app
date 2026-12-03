package io.github.escumartin.neocatecumenal.spaces.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingCounter;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueBookingRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.VenueRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.ActorRole;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import io.github.escumartin.neocatecumenal.spaces.domain.Venue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBooking;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueBookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueId;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueName;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueNameTaken;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueOccupied;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class VenuePersistenceIT {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 10, 0);
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final LocalDate SUNDAY = LocalDate.of(2030, 5, 19);
    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private VenueRepository venues;

    @Autowired
    private VenueBookingRepository bookings;

    @Autowired
    private VenueBookingCounter counter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final Actor admin = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, COMMUNITY);

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("truncate venue_booking, venue cascade");
    }

    private Venue newVenue(VenueKind kind, String name) {
        return venues.save(Venue.create(admin, kind, new VenueName(name)));
    }

    private VenueBooking confirm(Venue venue, UUID event, LocalDate first, LocalDate last) {
        return bookings.save(VenueBooking.confirm(venue, COMMUNITY, new EventId(event), first.atStartOfDay(), last, NOW));
    }

    @Test
    void savesAndReadsAVenue() {
        Venue saved = newVenue(VenueKind.HOTEL, "Sea view");

        Venue found = venues.findById(saved.id()).orElseThrow();

        assertThat(found.name()).isEqualTo(new VenueName("Sea view"));
        assertThat(found.kind()).isEqualTo(VenueKind.HOTEL);
        assertThat(found.active()).isTrue();
    }

    @Test
    void savesAnUpdatedNameAndStateOfAnExistingVenue() {
        Venue saved = newVenue(VenueKind.HOTEL, "Sea view");
        saved.rename(admin, new VenueName("Harbour inn"));
        saved.deactivate(admin, 0);

        venues.save(saved);

        Venue found = venues.findById(saved.id()).orElseThrow();
        assertThat(found.name()).isEqualTo(new VenueName("Harbour inn"));
        assertThat(found.active()).isFalse();
    }

    @Test
    void findsVenuesWithTheLocksOfTheCaller() {
        Venue saved = newVenue(VenueKind.RESTAURANT, "Old mill");

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(venues.findByIdForBooking(saved.id())).isPresent();
            assertThat(venues.findByIdForUpdate(saved.id())).isPresent();
            assertThat(venues.findByIdForBooking(new VenueId(UUID.randomUUID()))).isEmpty();
        });
    }

    @Test
    void listsOnlyActiveVenuesOrderedByName() {
        newVenue(VenueKind.HOTEL, "b hotel");
        newVenue(VenueKind.RESTAURANT, "A mill");
        Venue gone = newVenue(VenueKind.HOTEL, "c hotel");
        gone.deactivate(admin, 0);
        venues.save(gone);

        assertThat(venues.findAllActive()).extracting(venue -> venue.name().value())
                .containsExactly("A mill", "b hotel");
    }

    @Test
    void findsSeveralVenuesByIdIncludingInactiveOnes() {
        Venue first = newVenue(VenueKind.HOTEL, "Sea view");
        Venue second = newVenue(VenueKind.RESTAURANT, "Old mill");
        second.deactivate(admin, 0);
        venues.save(second);

        assertThat(venues.findAllById(List.of(first.id(), second.id(), new VenueId(UUID.randomUUID()))))
                .extracting(Venue::id).containsExactlyInAnyOrder(first.id(), second.id());
    }

    @Test
    void checksActiveNamesIgnoringCaseWithinAKind() {
        newVenue(VenueKind.HOTEL, "Sea view");

        assertThat(venues.existsActiveByKindAndName(VenueKind.HOTEL, new VenueName("SEA VIEW"))).isTrue();
        assertThat(venues.existsActiveByKindAndName(VenueKind.RESTAURANT, new VenueName("Sea view"))).isFalse();
    }

    @Test
    void translatesAnActiveNameCollisionIntoVenueNameTaken() {
        newVenue(VenueKind.HOTEL, "Sea view");

        assertThatThrownBy(() -> venues.save(Venue.create(admin, VenueKind.HOTEL, new VenueName("sea view"))))
                .isInstanceOf(VenueNameTaken.class);
    }

    @Test
    void savesAndReadsAVenueBooking() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        UUID event = UUID.randomUUID();
        VenueBooking saved = confirm(hotel, event, SATURDAY, SUNDAY);

        VenueBooking found = bookings.findById(saved.id()).orElseThrow();

        assertThat(found.venueId()).isEqualTo(hotel.id());
        assertThat(found.eventId()).isEqualTo(new EventId(event));
        assertThat(found.communityId()).isEqualTo(COMMUNITY);
        assertThat(found.firstDate()).isEqualTo(SATURDAY);
        assertThat(found.lastDate()).isEqualTo(SUNDAY);
        assertThat(found.status()).isEqualTo(VenueBookingStatus.CONFIRMED);
    }

    @Test
    void persistsTheStartInstantOfTheEvent() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        LocalDateTime startsAt = SATURDAY.atTime(20, 0);
        VenueBooking saved = bookings.save(VenueBooking.confirm(hotel, COMMUNITY, new EventId(UUID.randomUUID()),
                startsAt, SATURDAY, NOW));

        VenueBooking found = bookings.findById(saved.id()).orElseThrow();

        assertThat(found.startsAt()).isEqualTo(startsAt);
        assertThat(found.firstDate()).isEqualTo(SATURDAY);
    }

    @Test
    void aBookingWithoutStartInstantStartsAtTheBeginningOfItsFirstDay() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        UUID id = UUID.randomUUID();
        jdbc.update("insert into venue_booking (id, venue_id, community_id, event_id, first_date, last_date, status, "
                + "version, created_at) values (?, ?, ?, ?, ?, ?, 'CONFIRMED', 0, now())", id, hotel.id().value(),
                COMMUNITY.value(), UUID.randomUUID(), SATURDAY, SUNDAY);

        VenueBooking found = bookings.findById(new VenueBookingId(id)).orElseThrow();

        assertThat(found.startsAt()).isEqualTo(SATURDAY.atStartOfDay());
    }

    @Test
    void persistsACancellationAndATransfer() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        VenueBooking booking = confirm(hotel, UUID.randomUUID(), SATURDAY, SUNDAY);
        CommunityId other = new CommunityId(UUID.randomUUID());
        booking.cancel(NOW);
        booking.transferTo(other, NOW);

        bookings.save(booking);

        VenueBooking found = bookings.findById(booking.id()).orElseThrow();
        assertThat(found.status()).isEqualTo(VenueBookingStatus.CANCELLED);
        assertThat(found.communityId()).isEqualTo(other);
    }

    @Test
    void findsOnlyTheConfirmedBookingOfAnEvent() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        UUID event = UUID.randomUUID();
        VenueBooking cancelled = confirm(hotel, event, SATURDAY, SATURDAY);
        cancelled.cancel(NOW);
        bookings.save(cancelled);
        VenueBooking active = confirm(hotel, event, SUNDAY, SUNDAY);

        assertThat(bookings.findActiveByEventId(new EventId(event))).map(VenueBooking::id).contains(active.id());
        assertThat(bookings.findActiveByEventId(new EventId(UUID.randomUUID()))).isEmpty();
    }

    @Test
    void findsSeveralBookingsById() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        VenueBooking first = confirm(hotel, UUID.randomUUID(), SATURDAY, SATURDAY);
        VenueBooking second = confirm(hotel, UUID.randomUUID(), SUNDAY, SUNDAY);

        assertThat(bookings.findAllById(List.of(first.id(), second.id(), new VenueBookingId(UUID.randomUUID()))))
                .extracting(VenueBooking::id).containsExactlyInAnyOrder(first.id(), second.id());
    }

    @Test
    void reportsTheConflictingDaysOfConfirmedBookingsOnly() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        confirm(hotel, UUID.randomUUID(), SUNDAY, SUNDAY.plusDays(1));
        VenueBooking cancelled = confirm(hotel, UUID.randomUUID(), SATURDAY, SATURDAY);
        cancelled.cancel(NOW);
        bookings.save(cancelled);

        assertThat(bookings.findConflicts(hotel.id(), SATURDAY, SUNDAY, Optional.empty())).containsExactly(SUNDAY);
    }

    @Test
    void excludesTheBookingOfTheGivenEventFromTheConflicts() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        UUID event = UUID.randomUUID();
        confirm(hotel, event, SATURDAY, SUNDAY);

        assertThat(bookings.findConflicts(hotel.id(), SATURDAY, SUNDAY, Optional.of(new EventId(event)))).isEmpty();
        assertThat(bookings.findConflicts(hotel.id(), SATURDAY, SUNDAY, Optional.of(new EventId(UUID.randomUUID()))))
                .containsExactly(SATURDAY, SUNDAY);
    }

    @Test
    void ignoresTheBookingsOfOtherVenues() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        Venue restaurant = newVenue(VenueKind.RESTAURANT, "Old mill");
        confirm(restaurant, UUID.randomUUID(), SATURDAY, SUNDAY);

        assertThat(bookings.findConflicts(hotel.id(), SATURDAY, SUNDAY, Optional.empty())).isEmpty();
    }

    @Test
    void translatesTheExclusionViolationIntoVenueOccupied() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        confirm(hotel, UUID.randomUUID(), SATURDAY, SUNDAY);

        assertThatThrownBy(() -> confirm(hotel, UUID.randomUUID(), SUNDAY, SUNDAY.plusDays(1)))
                .isInstanceOf(VenueOccupied.class);
    }

    @Test
    void knowsWhetherACommunityHoldsAnyVenueBooking() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        confirm(hotel, UUID.randomUUID(), SATURDAY, SUNDAY);

        assertThat(bookings.existsByCommunity(COMMUNITY)).isTrue();
        assertThat(bookings.existsByCommunity(new CommunityId(UUID.randomUUID()))).isFalse();
    }

    @Test
    void deletesTheBookingsEndedBeforeTheGivenDate() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        jdbc.update("""
                insert into venue_booking (id, venue_id, community_id, event_id, first_date, last_date, status,
                    version, created_at)
                values (?, ?, ?, ?, '2020-01-01'::date, '2020-01-02'::date, 'CONFIRMED', 0, now())
                """, UUID.randomUUID(), hotel.id().value(), COMMUNITY.value(), UUID.randomUUID());
        VenueBooking recent = confirm(hotel, UUID.randomUUID(), SATURDAY, SUNDAY);

        int deleted = bookings.deleteWithLastDateBefore(LocalDate.of(2025, 1, 1));

        assertThat(deleted).isEqualTo(1);
        assertThat(bookings.findById(recent.id())).isPresent();
    }

    @Test
    void countsTheConfirmedBookingsStartingOrContinuingAfterToday() {
        Venue hotel = newVenue(VenueKind.HOTEL, "Sea view");
        confirm(hotel, UUID.randomUUID(), SATURDAY, SUNDAY);
        confirm(hotel, UUID.randomUUID(), SUNDAY.plusDays(7), SUNDAY.plusDays(8));
        VenueBooking cancelled = confirm(hotel, UUID.randomUUID(), SUNDAY.plusDays(14), SUNDAY.plusDays(14));
        cancelled.cancel(NOW);
        bookings.save(cancelled);
        jdbc.update("""
                insert into venue_booking (id, venue_id, community_id, event_id, first_date, last_date, status,
                    version, created_at)
                values (?, ?, ?, ?, '2020-01-01'::date, '2020-01-02'::date, 'CONFIRMED', 0, now())
                """, UUID.randomUUID(), hotel.id().value(), COMMUNITY.value(), UUID.randomUUID());

        assertThat(counter.activeFutureBookings(hotel.id(), NOW.toLocalDate())).isEqualTo(2);
    }
}
