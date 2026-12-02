package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceBody;
import io.github.escumartin.neocatecumenal.agenda.domain.EditScope;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Price;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import io.github.escumartin.neocatecumenal.spaces.application.port.in.DeactivateVenue;
import io.github.escumartin.neocatecumenal.spaces.domain.VenueHasActiveBookings;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class PassageVenueIT {

    private static final int CONTENDERS = 6;
    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final CommunityId B = new CommunityId(UUID.randomUUID());
    private static final EventTitle PASSAGE = new EventTitle("Passage");
    private static final EventContentFields NO_FIELDS = new EventContentFields(null, null, null, null);
    private static final EventContentFields CONVIVENCE = new EventContentFields(null, new ConvivenceBody("Bring food"),
            new Price(new BigDecimal("15.00")), null);

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateEvent createEvent;

    @Autowired
    private DeleteEvent deleteEvent;

    @Autowired
    private DeactivateVenue deactivateVenue;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor moderatorA = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, A);
    private final Actor moderatorB = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, B);
    private final LocalDate saturday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(8)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));

    private VenueId hotel;
    private VenueId otherHotel;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room "
                + "cascade");
        int number = 1;
        for (CommunityId community : new CommunityId[] {A, B}) {
            jdbc.update("insert into identity_community (id, number, active) values (?, ?, true) "
                    + "on conflict (id) do nothing", community.value(), number++);
        }
        hotel = venue("Sea view");
        otherHotel = venue("Mountain view");
    }

    private VenueId venue(String name) {
        VenueId id = new VenueId(UUID.randomUUID());
        jdbc.update("insert into venue (id, kind, name, active, version, created_at) values (?, 'HOTEL', ?, true, 0, "
                + "now())", id.value(), name);
        return id;
    }

    private EventSchedule saturdayToSunday(int weeksAhead) {
        return new EventSchedule.FullDays(saturday.plusWeeks(weeksAhead), saturday.plusWeeks(weeksAhead).plusDays(1));
    }

    private EventSchedule fridayToSunday(int weeksAhead) {
        return new EventSchedule.FullDays(saturday.plusWeeks(weeksAhead).minusDays(1),
                saturday.plusWeeks(weeksAhead).plusDays(1));
    }

    private EventDetails passage(Actor actor, VenueId venue, EventSchedule schedule) {
        return createEvent.create(actor, null, EventType.PASSAGE, PASSAGE, schedule,
                new EventPlace.VenuePlace(venue, null), NO_FIELDS);
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private List<String> bookingsOf(EventDetails event) {
        return jdbc.queryForList("select status || ' ' || first_date || ' ' || last_date from venue_booking "
                + "where event_id = ? order by created_at", String.class, event.event().id().value());
    }

    @Test
    void aPassageInAHotelCreatesAConfirmedBookingOfItsDays() {
        EventDetails created = passage(moderatorA, hotel, fridayToSunday(0));

        assertThat(bookingsOf(created)).containsExactly("CONFIRMED " + saturday.minusDays(1) + " "
                + saturday.plusDays(1));
        assertThat(jdbc.queryForObject("select venue_id from event where id = ?", UUID.class,
                created.event().id().value())).isEqualTo(hotel.value());
        assertThat(jdbc.queryForObject("select type from event where id = ?", String.class,
                created.event().id().value())).isEqualTo("PASSAGE");
    }

    @Test
    void theSameWeekendInTheSameHotelForAnotherCommunityIsRejectedWithItsDays() {
        passage(moderatorA, hotel, saturdayToSunday(0));

        assertThatThrownBy(() -> passage(moderatorB, hotel, saturdayToSunday(0))).isInstanceOfSatisfying(
                VenueOccupied.class, failure -> assertThat(failure.dates()).containsExactly(saturday,
                        saturday.plusDays(1)));
        assertThat(count("event")).isEqualTo(1);
        assertThat(count("venue_booking")).isEqualTo(1);
    }

    @Test
    void aPassageEnclosingAnotherInTheSameHotelIsRejectedWithTheSharedDays() {
        passage(moderatorA, hotel, saturdayToSunday(0));

        assertThatThrownBy(() -> passage(moderatorB, hotel, fridayToSunday(0))).isInstanceOfSatisfying(
                VenueOccupied.class, failure -> assertThat(failure.dates()).containsExactly(saturday,
                        saturday.plusDays(1)));
        assertThat(count("event")).isEqualTo(1);
    }

    @Test
    void aPassageInsideAnotherInTheSameHotelIsRejectedWithTheSharedDays() {
        passage(moderatorA, hotel, fridayToSunday(0));

        assertThatThrownBy(() -> passage(moderatorB, hotel, saturdayToSunday(0))).isInstanceOfSatisfying(
                VenueOccupied.class, failure -> assertThat(failure.dates()).containsExactly(saturday,
                        saturday.plusDays(1)));
        assertThat(count("event")).isEqualTo(1);
    }

    @Test
    void aOneDayConvivenceOnTheSundayOfTheWeekendOccupiesTheHotelForThePassage() {
        createEvent.create(moderatorA, null, EventType.CONVIVENCE, new EventTitle("Convivence"),
                new EventSchedule.SingleDay(saturday.plusDays(1), new TimeSlot(LocalTime.of(10, 0),
                        LocalTime.of(18, 0))), new EventPlace.VenuePlace(hotel, null), CONVIVENCE);

        assertThatThrownBy(() -> passage(moderatorB, hotel, saturdayToSunday(0))).isInstanceOfSatisfying(
                VenueOccupied.class, failure -> assertThat(failure.dates()).containsExactly(saturday.plusDays(1)));
        assertThat(count("event")).isEqualTo(1);
    }

    @Test
    void anotherHotelOrAnotherWeekendDoesNotConflict() {
        passage(moderatorA, hotel, saturdayToSunday(0));

        passage(moderatorB, otherHotel, saturdayToSunday(0));
        passage(moderatorB, hotel, fridayToSunday(1));

        assertThat(count("event")).isEqualTo(3);
        assertThat(count("venue_booking where status = 'CONFIRMED'")).isEqualTo(3);
    }

    @Test
    void concurrentCreationsOfTheSameWeekendLeaveASinglePassage() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger occupied = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(CONTENDERS);
        List<Future<?>> futures = new ArrayList<>();
        for (int contender = 0; contender < CONTENDERS; contender++) {
            Actor actor = contender % 2 == 0 ? moderatorA : moderatorB;
            futures.add(executor.submit(() -> {
                start.await();
                try {
                    passage(actor, hotel, saturdayToSunday(0));
                    created.incrementAndGet();
                } catch (VenueOccupied rejected) {
                    occupied.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        executor.shutdown();

        assertThat(created.get()).isEqualTo(1);
        assertThat(occupied.get()).isEqualTo(CONTENDERS - 1);
        assertThat(count("event")).isEqualTo(1);
        assertThat(count("venue_booking where status = 'CONFIRMED'")).isEqualTo(1);
    }

    @Test
    void deletingAPassageFreesTheHotelForAnotherCommunity() {
        EventDetails first = passage(moderatorA, hotel, saturdayToSunday(0));

        deleteEvent.delete(moderatorA, first.event().id(), EditScope.OCCURRENCE);
        EventDetails second = passage(moderatorB, hotel, saturdayToSunday(0));

        assertThat(bookingsOf(first)).containsExactly("CANCELLED " + saturday + " " + saturday.plusDays(1));
        assertThat(bookingsOf(second)).containsExactly("CONFIRMED " + saturday + " " + saturday.plusDays(1));
    }

    @Test
    void aHotelWithFutureConfirmedPassagesCannotBeDeactivatedAndReportsHowMany() {
        passage(moderatorA, hotel, saturdayToSunday(0));
        passage(moderatorB, hotel, saturdayToSunday(1));
        io.github.escumartin.neocatecumenal.spaces.domain.Actor administrator =
                new io.github.escumartin.neocatecumenal.spaces.domain.Actor(
                        new io.github.escumartin.neocatecumenal.spaces.domain.UserId(UUID.randomUUID()),
                        io.github.escumartin.neocatecumenal.spaces.domain.ActorRole.ADMINISTRATOR,
                        new io.github.escumartin.neocatecumenal.spaces.domain.CommunityId(A.value()));
        io.github.escumartin.neocatecumenal.spaces.domain.VenueId id =
                new io.github.escumartin.neocatecumenal.spaces.domain.VenueId(hotel.value());

        assertThatThrownBy(() -> deactivateVenue.deactivate(administrator, id)).isInstanceOfSatisfying(
                VenueHasActiveBookings.class, failure -> assertThat(failure.count()).isEqualTo(2));
        assertThat(jdbc.queryForObject("select active from venue where id = ?", Boolean.class, hotel.value()))
                .isTrue();
    }
}
