package io.github.escumartin.neocatecumenal.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.agenda.application.port.in.EventDetails;
import io.github.escumartin.neocatecumenal.agenda.application.service.CreateEventService;
import io.github.escumartin.neocatecumenal.agenda.domain.Actor;
import io.github.escumartin.neocatecumenal.agenda.domain.ActorRole;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import io.github.escumartin.neocatecumenal.agenda.domain.EventPlace;
import io.github.escumartin.neocatecumenal.agenda.domain.EventSchedule;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.EventType;
import io.github.escumartin.neocatecumenal.agenda.domain.Readings;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomId;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.UserId;
import io.github.escumartin.neocatecumenal.agenda.domain.WordContent;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CreateWordServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-05-10T08:30:00Z"),
            ZoneId.of("Europe/Madrid"));
    private static final LocalDate TUESDAY = LocalDate.of(2030, 5, 14);
    private static final TimeSlot SLOT = new TimeSlot(LocalTime.of(18, 0), LocalTime.of(20, 0));
    private static final CommunityId OWN = new CommunityId(UUID.randomUUID());
    private static final RoomId ROOM = new RoomId(UUID.randomUUID());

    private final FakeSpaces spaces = new FakeSpaces();
    private final InMemoryEvents events = new InMemoryEvents();
    private final Actor moderator = new Actor(new UserId(UUID.randomUUID()), ActorRole.MODERATOR, OWN);

    private CreateEventService service;

    @BeforeEach
    void setUp() {
        service = new CreateEventService(spaces, events, new FakeCommunityDirectory(),
                new FakeConvivenceCalendarLock(), CLOCK);
    }

    private EventDetails createWord(String title, LocalDate date, Readings readings) {
        return service.create(moderator, null, EventType.WORD, new EventTitle(title),
                new EventSchedule.SingleDay(date, SLOT), new EventPlace.RoomPlace(ROOM),
                new WordContent(readings, null));
    }

    private void assertRejectedWith(Runnable creation, String field, String code) {
        assertThatThrownBy(creation::run).isInstanceOfSatisfying(AgendaFieldInvalid.class, failure -> {
            assertThat(failure.field()).isEqualTo(field);
            assertThat(failure.code()).isEqualTo(code);
        });
        assertThat(spaces.commands).isEmpty();
        assertThat(events.stored).isEmpty();
    }

    @Test
    void aWordOnATuesdayIsCreatedWithItsPendingBookingAndManageableByItsAuthor() {
        EventDetails created = createWord("Palabra", TUESDAY, new Readings("Psalm 1"));

        assertThat(created.event().type()).isEqualTo(EventType.WORD);
        assertThat(created.booking()).hasValueSatisfying(info -> {
            assertThat(info.status().name()).isEqualTo("PENDING");
            assertThat(info.placeName()).isEqualTo(FakeSpaces.ROOM_NAME);
        });
        assertThat(created.canManage()).isTrue();
        assertThat(events.stored).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"palabra", "PALABRA", "Penitencial", "penitencial"})
    void bothAcceptedTitlesAreCaseInsensitive(String title) {
        createWord(title, TUESDAY, new Readings("Psalm 1"));

        assertThat(events.stored).hasSize(1);
    }

    @Test
    void aWordOnASaturdayIsRejectedBeforeBookingAnything() {
        assertRejectedWith(() -> createWord("Palabra", LocalDate.of(2030, 5, 18), new Readings("Psalm 1")), "date",
                "DAY_NOT_ALLOWED");
    }

    @Test
    void aWordOnASundayIsRejectedBeforeBookingAnything() {
        assertRejectedWith(() -> createWord("Palabra", LocalDate.of(2030, 5, 19), new Readings("Psalm 1")), "date",
                "DAY_NOT_ALLOWED");
    }

    @Test
    void aTitleOtherThanTheAcceptedOnesIsRejectedBeforeBookingAnything() {
        assertRejectedWith(() -> createWord("Misa", TUESDAY, new Readings("Psalm 1")), "title",
                "TITLE_NOT_ALLOWED");
    }

    @Test
    void aWordWithoutReadingsIsRejectedBeforeBookingAnything() {
        assertRejectedWith(() -> createWord("Palabra", TUESDAY, null), "readings", "REQUIRED");
    }

    @Test
    void aWordWithoutARoomIsRejectedBeforeBookingAnything() {
        assertRejectedWith(() -> service.create(moderator, null, EventType.WORD, new EventTitle("Palabra"),
                new EventSchedule.SingleDay(TUESDAY, SLOT), new EventPlace.NoPlace(),
                new WordContent(new Readings("Psalm 1"), null)), "place", "PLACE_REQUIRED");
    }
}
