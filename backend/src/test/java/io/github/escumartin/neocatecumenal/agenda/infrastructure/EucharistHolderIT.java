package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEventCommand;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueId;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class EucharistHolderIT {

    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final CommunityId B = new CommunityId(UUID.randomUUID());
    private static final CommunityId C = new CommunityId(UUID.randomUUID());
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(21, 0));
    private static final EventTitle TITLE = new EventTitle("Eucharist");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private CreateEvent createEvent;

    @Autowired
    private EditEvent editEvent;

    @MockitoSpyBean
    private EventRepository events;

    @Autowired
    private JdbcTemplate jdbc;

    private final Actor administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, A);
    private final LocalDate saturday = LocalDate.now(ZoneId.of("Europe/Madrid")).plusDays(8)
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));

    private RoomId room;
    private VenueId restaurant;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate event, venue_booking, venue, booking_status_change, booking, booking_request, room "
                + "cascade");
        int number = 1;
        for (CommunityId community : new CommunityId[] {A, B, C}) {
            jdbc.update("insert into identity_community (id, number, active) values (?, ?, true) "
                    + "on conflict (id) do nothing", community.value(), number++);
        }
        room = new RoomId(UUID.randomUUID());
        jdbc.update("insert into room (id, name, active, version, created_at) values (?, 'Main hall', true, 0, now())",
                room.value());
        restaurant = new VenueId(UUID.randomUUID());
        jdbc.update("insert into venue (id, kind, name, active, version, created_at) "
                + "values (?, 'RESTAURANT', 'Old mill', true, 0, now())", restaurant.value());
    }

    private EventDetails createEucharist(EventPlace place, CommunityId holder, CommunityId... participants) {
        return createEvent.create(administrator, A, EventType.EUCHARIST, TITLE,
                new EventSchedule.SingleDay(saturday, SLOT), place,
                new EventContentFields(null, null, null, Set.of(participants), holder));
    }

    private EventDetails remove(EventDetails eucharist, EventPlace place, CommunityId... remaining) {
        return editEvent.edit(administrator, eucharist.event().id(), new EditEventCommand(0, TITLE,
                new EventSchedule.SingleDay(saturday, SLOT), place,
                new EventContentFields(null, null, null, Set.of(remaining))));
    }

    private UUID eventHolder(EventDetails eucharist) {
        return jdbc.queryForObject("select community_id from event where id = ?", UUID.class,
                eucharist.event().id().value());
    }

    private UUID requestHolder(EventDetails eucharist) {
        return jdbc.queryForObject("select community_id from booking_request where event_id = ?", UUID.class,
                eucharist.event().id().value());
    }

    @Test
    void removingTheHolderPassesTheEventAndTheRoomRequestToTheLowestNumberedRemainingCommunity() {
        EventDetails eucharist = createEucharist(new EventPlace.RoomPlace(room), A, A, C, B);

        remove(eucharist, new EventPlace.RoomPlace(room), C, B);

        assertThat(eventHolder(eucharist)).isEqualTo(B.value());
        assertThat(requestHolder(eucharist)).isEqualTo(B.value());
        assertThat(jdbc.queryForObject("select count(*) from event_participant where event_id = ?", Integer.class,
                eucharist.event().id().value())).isEqualTo(2);
    }

    @Test
    void aRejectedRoomRequestPassesToTheRemainingHolderWithoutChangingItsStatus() {
        EventDetails eucharist = createEucharist(new EventPlace.RoomPlace(room), A, A, B);
        jdbc.update("update booking_request set status = 'REJECTED', rejection_reason = 'Closed' where event_id = ?",
                eucharist.event().id().value());

        remove(eucharist, new EventPlace.RoomPlace(room), B);

        assertThat(requestHolder(eucharist)).isEqualTo(B.value());
        assertThat(jdbc.queryForObject("select status from booking_request where event_id = ?", String.class,
                eucharist.event().id().value())).isEqualTo("REJECTED");
    }

    @Test
    void aCancelledVenueBookingAlsoPassesToTheRemainingHolder() {
        EventDetails eucharist = createEucharist(new EventPlace.VenuePlace(restaurant, null), A, A, B);
        jdbc.update("update venue_booking set status = 'CANCELLED' where event_id = ?",
                eucharist.event().id().value());

        remove(eucharist, new EventPlace.VenuePlace(restaurant, null), B);

        assertThat(jdbc.queryForObject("select community_id from venue_booking where event_id = ?", UUID.class,
                eucharist.event().id().value())).isEqualTo(B.value());
        assertThat(jdbc.queryForObject("select status from venue_booking where event_id = ?", String.class,
                eucharist.event().id().value())).isEqualTo("CANCELLED");
    }

    @Test
    void aFailureAfterTheTransferRollsBackTheNewHolder() {
        EventDetails eucharist = createEucharist(new EventPlace.RoomPlace(room), A, A, B);
        doThrow(new ConcurrentModification()).when(events).save(any());

        assertThatThrownBy(() -> remove(eucharist, new EventPlace.RoomPlace(room), B))
                .isInstanceOf(ConcurrentModification.class);

        assertThat(requestHolder(eucharist)).isEqualTo(A.value());
        assertThat(eventHolder(eucharist)).isEqualTo(A.value());
    }

    @Test
    void anEucharistWithoutPlaceIsHeldByTheLowestNumberedParticipant() {
        EventDetails eucharist = createEucharist(new EventPlace.NoPlace(), null, C, B);

        assertThat(eventHolder(eucharist)).isEqualTo(B.value());
        assertThat(jdbc.queryForObject("select count(*) from booking_request", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from venue_booking", Integer.class)).isZero();
    }
}
