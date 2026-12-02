package io.github.escumartin.neocatecumenal.spaces.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.spaces.application.port.out.BookingRequestRepository;
import io.github.escumartin.neocatecumenal.spaces.application.port.out.RoomRepository;
import io.github.escumartin.neocatecumenal.spaces.domain.Actor;
import io.github.escumartin.neocatecumenal.spaces.domain.ActorRole;
import io.github.escumartin.neocatecumenal.spaces.domain.Booking;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequest;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingRequestId;
import io.github.escumartin.neocatecumenal.spaces.domain.BookingStatus;
import io.github.escumartin.neocatecumenal.spaces.domain.CommunityId;
import io.github.escumartin.neocatecumenal.spaces.domain.EventId;
import io.github.escumartin.neocatecumenal.spaces.domain.Reason;
import io.github.escumartin.neocatecumenal.spaces.domain.Room;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomId;
import io.github.escumartin.neocatecumenal.spaces.domain.RoomName;
import io.github.escumartin.neocatecumenal.spaces.domain.SeriesOccurrence;
import io.github.escumartin.neocatecumenal.spaces.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.spaces.domain.UserId;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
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
class BookingRequestEventPersistenceIT {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 5, 10, 10, 0);
    private static final Instant AT = Instant.parse("2030-05-10T08:00:00Z");
    private static final LocalDate SATURDAY = LocalDate.of(2030, 5, 18);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(19, 0), LocalTime.of(20, 30));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final UserId CREATOR = new UserId(UUID.randomUUID());

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private BookingRequestRepository requests;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private JdbcTemplate jdbc;

    private Room room;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate booking_status_change, booking, booking_request, room cascade");
        room = rooms.save(Room.create(new Actor(CREATOR, ActorRole.ADMINISTRATOR, OWN), new RoomName("Main hall")));
    }

    private BookingRequest series(UUID first, UUID second) {
        return requests.save(BookingRequest.forEventSeries(CREATOR, OWN, room.id(),
                List.of(new SeriesOccurrence(new EventId(first), SATURDAY),
                        new SeriesOccurrence(new EventId(second), SATURDAY.plusWeeks(1))),
                SLOT, new Reason("Weekly word"), null, NOW, AT));
    }

    @Test
    void persistsTheEventOfEachBookingOfASeries() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        BookingRequest saved = series(first, second);

        BookingRequest found = requests.findById(saved.id()).orElseThrow();

        assertThat(found.eventId()).isEmpty();
        assertThat(found.bookings()).extracting(Booking::eventId)
                .containsExactly(new EventId(first), new EventId(second));
    }

    @Test
    void persistsATransferOfTheHolder() {
        BookingRequest saved = series(UUID.randomUUID(), UUID.randomUUID());
        CommunityId other = new CommunityId(UUID.randomUUID());
        saved.transferTo(other, java.time.LocalDateTime.of(2000, 1, 1, 0, 0));

        requests.save(saved);

        assertThat(requests.findById(saved.id()).orElseThrow().communityId()).isEqualTo(other);
    }

    @Test
    void persistsACancellationOnBehalfOfTheEvent() {
        BookingRequest saved = series(UUID.randomUUID(), UUID.randomUUID());
        saved.cancelBookingOnBehalfOfEvent(CREATOR, saved.bookings().get(0).id(), NOW, AT);

        requests.save(saved);

        assertThat(requests.findById(saved.id()).orElseThrow().bookings()).extracting(Booking::status)
                .containsExactly(BookingStatus.CANCELLED, BookingStatus.PENDING);
    }

    @Test
    void findsSeveralRequestsById() {
        BookingRequest first = series(UUID.randomUUID(), UUID.randomUUID());
        BookingRequest second = requests.save(BookingRequest.forEvent(CREATOR, OWN, room.id(),
                SATURDAY.plusWeeks(3), SLOT, new Reason("Opening word"), new EventId(UUID.randomUUID()), NOW, AT));

        assertThat(requests.findAllById(List.of(first.id(), second.id(), new BookingRequestId(UUID.randomUUID()))))
                .extracting(BookingRequest::id).containsExactlyInAnyOrder(first.id(), second.id());
    }

    @Test
    void conflictsIgnoreTheBookingsOfTheExcludedEvent() {
        UUID event = UUID.randomUUID();
        requests.save(BookingRequest.forEvent(CREATOR, OWN, room.id(), SATURDAY, SLOT, new Reason("Opening word"),
                new EventId(event), NOW, AT));
        RoomId roomId = room.id();

        assertThat(requests.findConflicts(roomId, List.of(SATURDAY), SLOT, Optional.empty())).hasSize(1);
        assertThat(requests.findConflicts(roomId, List.of(SATURDAY), SLOT, Optional.of(new EventId(event)))).isEmpty();
        assertThat(requests.findConflicts(roomId, List.of(SATURDAY), SLOT)).hasSize(1);
    }

    @Test
    void aCancelledRequestOfAnEventAllowsANewActiveOne() {
        UUID event = UUID.randomUUID();
        BookingRequest first = requests.save(BookingRequest.forEvent(CREATOR, OWN, room.id(), SATURDAY, SLOT,
                new Reason("Opening word"), new EventId(event), NOW, AT));
        first.cancelOnBehalfOfEvent(CREATOR, NOW, AT);
        requests.save(first);

        BookingRequest second = requests.save(BookingRequest.forEvent(CREATOR, OWN, room.id(), SATURDAY.plusDays(1),
                SLOT, new Reason("Opening word"), new EventId(event), NOW, AT));

        assertThat(requests.findById(second.id())).isPresent();
    }
}
