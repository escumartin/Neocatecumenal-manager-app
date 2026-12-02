package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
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
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
class EventVenueBookingIT {

    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final CommunityId B = new CommunityId(UUID.randomUUID());
    private static final EventTitle TITLE = new EventTitle("Convivence");
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0));
    private static final EventContentFields CONTENT = new EventContentFields(null, new ConvivenceBody("Bring food"),
            new Price(new BigDecimal("15.00")), null);

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateEvent createEvent;

    @Autowired
    private EditEvent editEvent;

    @Autowired
    private DeleteEvent deleteEvent;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor moderatorA = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, A);
    private final Actor moderatorB = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, B);
    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, A);
    private final LocalDate saturday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(8)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));

    private VenueId restaurant;
    private VenueId hotel;
    private RoomId room;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room "
                + "cascade");
        int number = 1;
        for (CommunityId community : new CommunityId[] {A, B}) {
            jdbc.update("insert into identity_community (id, number, active) values (?, ?, true) "
                    + "on conflict (id) do nothing", community.value(), number++);
        }
        restaurant = venue("RESTAURANT", "Old mill");
        hotel = venue("HOTEL", "Sea view");
        room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, 'Main hall', true, 0, now())",
                room.value());
    }

    private VenueId venue(String kind, String name) {
        VenueId id = new VenueId(UUID.randomUUID());
        jdbc.update("insert into venue (id, kind, name, active, version, created_at) values (?, ?, ?, true, 0, now())",
                id.value(), kind, name);
        return id;
    }

    private EventSchedule weekend(int weeksAhead) {
        return new EventSchedule.FullDays(saturday.plusWeeks(weeksAhead), saturday.plusWeeks(weeksAhead).plusDays(1));
    }

    private EventDetails createWeekend(Actor actor, VenueId venue, int weeksAhead) {
        return createEvent.create(actor, null, EventType.CONVIVENCE, TITLE, weekend(weeksAhead),
                new EventPlace.VenuePlace(venue, null), CONTENT);
    }

    private EventDetails moveWeekend(Actor actor, EventDetails convivence, VenueId venue, int weeksAhead) {
        return editEvent.edit(actor, convivence.event().id(), new EditEventCommand(0, TITLE, weekend(weeksAhead),
                new EventPlace.VenuePlace(venue, null), CONTENT));
    }

    private List<String> bookingsOf(EventDetails event) {
        return jdbc.queryForList("select status || ' ' || first_date || ' ' || last_date from venue_booking "
                + "where event_id = ? order by created_at", String.class, event.event().id().value());
    }

    private UUID venueOf(EventDetails event) {
        return jdbc.queryForObject("select venue_id from event where id = ?", UUID.class,
                event.event().id().value());
    }

    @Test
    void aWeekendConvivenceInARestaurantCreatesAConfirmedVenueBooking() {
        EventDetails convivence = createWeekend(moderatorA, restaurant, 0);

        assertThat(bookingsOf(convivence)).containsExactly("CONFIRMED " + saturday + " " + saturday.plusDays(1));
        assertThat(venueOf(convivence)).isEqualTo(restaurant.value());
        assertThat(convivence.booking()).hasValueSatisfying(info -> assertThat(info.status().name())
                .isEqualTo("CONFIRMED"));
    }

    @Test
    void anEucharistInARestaurantCreatesAConfirmedVenueBookingForItsDay() {
        EventDetails eucharist = createEvent.create(administrator, A, EventType.EUCHARIST,
                new EventTitle("Eucharist"), new EventSchedule.SingleDay(saturday, SLOT),
                new EventPlace.VenuePlace(restaurant, null),
                new EventContentFields(null, null, null, Set.of(A, B), A));

        assertThat(bookingsOf(eucharist)).containsExactly("CONFIRMED " + saturday + " " + saturday);
    }

    @Test
    void movingToDaysTakenInTheSameVenueFailsWithThoseDaysAndKeepsTheBookingAndTheEvent() {
        EventDetails mine = createWeekend(moderatorA, restaurant, 0);
        createWeekend(moderatorB, restaurant, 1);

        assertThatThrownBy(() -> moveWeekend(moderatorA, mine, restaurant, 1)).isInstanceOfSatisfying(
                VenueOccupied.class, failure -> assertThat(failure.dates()).containsExactly(saturday.plusWeeks(1),
                        saturday.plusWeeks(1).plusDays(1)));

        assertThat(bookingsOf(mine)).containsExactly("CONFIRMED " + saturday + " " + saturday.plusDays(1));
        assertThat(jdbc.queryForObject("select event_date from event where id = ?", LocalDate.class,
                mine.event().id().value())).isEqualTo(saturday);
    }

    @Test
    void movingToDaysTakenInAnotherVenueFailsAndKeepsTheBooking() {
        EventDetails mine = createWeekend(moderatorA, restaurant, 0);
        createWeekend(moderatorB, hotel, 1);

        assertThatThrownBy(() -> moveWeekend(moderatorA, mine, hotel, 1)).isInstanceOf(VenueOccupied.class);

        assertThat(bookingsOf(mine)).containsExactly("CONFIRMED " + saturday + " " + saturday.plusDays(1));
        assertThat(venueOf(mine)).isEqualTo(restaurant.value());
    }

    @Test
    void movingToFreeDaysReplacesTheVenueBooking() {
        EventDetails mine = createWeekend(moderatorA, restaurant, 0);

        moveWeekend(moderatorA, mine, hotel, 1);

        assertThat(bookingsOf(mine)).containsExactly("CANCELLED " + saturday + " " + saturday.plusDays(1),
                "CONFIRMED " + saturday.plusWeeks(1) + " " + saturday.plusWeeks(1).plusDays(1));
        assertThat(venueOf(mine)).isEqualTo(hotel.value());
    }

    @Test
    void anEucharistMovedFromARoomToARestaurantReplacesTheRequestWithAVenueBooking() {
        EventDetails eucharist = createEvent.create(administrator, A, EventType.EUCHARIST,
                new EventTitle("Eucharist"), new EventSchedule.SingleDay(saturday, SLOT),
                new EventPlace.RoomPlace(room), new EventContentFields(null, null, null, Set.of(A, B), A));

        editEvent.edit(administrator, eucharist.event().id(), new EditEventCommand(0, new EventTitle("Eucharist"),
                new EventSchedule.SingleDay(saturday, SLOT), new EventPlace.VenuePlace(restaurant, null),
                new EventContentFields(null, null, null, Set.of(A, B))));

        assertThat(jdbc.queryForObject("select status from booking_request where event_id = ?", String.class,
                eucharist.event().id().value())).isEqualTo("CANCELLED");
        assertThat(bookingsOf(eucharist)).containsExactly("CONFIRMED " + saturday + " " + saturday);
    }

    @Test
    void takingTheVenueAwayCancelsItsBooking() {
        EventDetails mine = createEvent.create(moderatorA, null, EventType.CONVIVENCE, TITLE,
                new EventSchedule.SingleDay(saturday.plusDays(1), SLOT), new EventPlace.VenuePlace(restaurant, null),
                CONTENT);

        editEvent.edit(moderatorA, mine.event().id(), new EditEventCommand(0, TITLE,
                new EventSchedule.SingleDay(saturday.plusDays(1), SLOT), new EventPlace.NoPlace(), CONTENT));

        assertThat(bookingsOf(mine)).containsExactly("CANCELLED " + saturday.plusDays(1) + " "
                + saturday.plusDays(1));
        assertThat(jdbc.queryForObject("select venue_id from event where id = ?", UUID.class,
                mine.event().id().value())).isNull();
    }

    @Test
    void deletingAnEventThatHasNotStartedCancelsItsVenueBooking() {
        EventDetails mine = createWeekend(moderatorA, restaurant, 0);

        deleteEvent.delete(moderatorA, mine.event().id(), EditScope.OCCURRENCE);

        assertThat(bookingsOf(mine)).containsExactly("CANCELLED " + saturday + " " + saturday.plusDays(1));
        assertThat(jdbc.queryForObject("select count(*) from event", Integer.class)).isZero();
    }

    @Test
    void deletingAnEventThatAlreadyStartedKeepsItsConfirmedVenueBooking() {
        LocalDate pastSaturday = saturday.minusWeeks(3);
        UUID event = UUID.randomUUID();
        UUID booking = UUID.randomUUID();
        jdbc.update("insert into venue_booking (id, venue_id, community_id, event_id, first_date, last_date, status, "
                + "version, created_at) values (?, ?, ?, ?, ?, ?, 'CONFIRMED', 0, now())", booking,
                restaurant.value(), A.value(), event, Date.valueOf(pastSaturday),
                Date.valueOf(pastSaturday.plusDays(1)));
        jdbc.update("insert into event (id, community_id, type, title, event_date, end_date, venue_id, venue_kind, "
                + "venue_booking_id, body, price, created_at, version) values (?, ?, 'CONVIVENCE', 'Convivence', "
                + "?, ?, ?, 'RESTAURANT', ?, 'Bring food', 15.00, now(), 0)", event, A.value(),
                Date.valueOf(pastSaturday), Date.valueOf(pastSaturday.plusDays(1)), restaurant.value(), booking);

        deleteEvent.delete(moderatorA, new io.github.escumartin.neocatecumenal.agenda.domain.EventId(event),
                EditScope.OCCURRENCE);

        assertThat(jdbc.queryForObject("select count(*) from event", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select status from venue_booking where id = ?", String.class, booking))
                .isEqualTo("CONFIRMED");
    }
}
