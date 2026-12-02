package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.Conflict;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceMonthTaken;
import io.github.escumartin.neocatecumenal.agenda.domain.EventAlreadyStarted;
import io.github.escumartin.neocatecumenal.agenda.domain.EventId;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomOccupied;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesScheduleLocked;
import io.github.escumartin.neocatecumenal.agenda.domain.TimeSlot;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import io.github.escumartin.neocatecumenal.agenda.infrastructure.in.rest.AgendaProblemHandler;
import io.github.escumartin.neocatecumenal.agenda.infrastructure.in.rest.ThrowingAgendaEndpoint;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AgendaProblemHandlerTest {

    private final ThrowingAgendaEndpoint endpoint = new ThrowingAgendaEndpoint();
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger handlerLogger = (Logger) LoggerFactory.getLogger(AgendaProblemHandler.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(endpoint).setControllerAdvice(new AgendaProblemHandler()).build();
        appender.start();
        handlerLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        handlerLogger.detachAppender(appender);
    }

    static Stream<Arguments> mappings() {
        return Stream.of(
                Arguments.of(new EventAlreadyStarted(), 409, "EVENT_ALREADY_STARTED"),
                Arguments.of(new SeriesScheduleLocked(), 409, "SERIES_SCHEDULE_LOCKED"),
                Arguments.of(new VenueInactive(), 409, "VENUE_INACTIVE"),
                Arguments.of(new ConcurrentModification(), 409, "CONCURRENT_MODIFICATION"),
                Arguments.of(new VenueNotFound(), 404, "NOT_FOUND"));
    }

    @ParameterizedTest
    @MethodSource("mappings")
    void mapsEachExceptionToItsStatusAndStableCode(RuntimeException failure, int status, String code)
            throws Exception {
        endpoint.failWith(failure);

        mockMvc.perform(get("/probe"))
                .andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.title").isNotEmpty());
    }

    @Test
    void convivenceMonthTakenCarriesTheExistingEvent() throws Exception {
        EventId existing = new EventId(UUID.randomUUID());
        endpoint.failWith(new ConvivenceMonthTaken(existing));

        mockMvc.perform(get("/probe"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONVIVENCE_MONTH_TAKEN"))
                .andExpect(jsonPath("$.existingEventId").value(existing.value().toString()));
    }

    @Test
    void venueOccupiedCarriesTheOccupiedDays() throws Exception {
        endpoint.failWith(new VenueOccupied(List.of(LocalDate.of(2030, 5, 18), LocalDate.of(2030, 5, 19))));

        mockMvc.perform(get("/probe"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VENUE_OCCUPIED"))
                .andExpect(jsonPath("$.occupiedDays.length()").value(2))
                .andExpect(jsonPath("$.occupiedDays[0]").value("2030-05-18"));
    }

    @Test
    void roomOccupiedCarriesTheConflictingSlots() throws Exception {
        endpoint.failWith(new RoomOccupied(List.of(
                new Conflict(LocalDate.of(2030, 5, 10), new TimeSlot(LocalTime.of(10, 0), LocalTime.of(12, 30))))));

        mockMvc.perform(get("/probe"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_OCCUPIED"))
                .andExpect(jsonPath("$.conflicts[0].date").value("2030-05-10"))
                .andExpect(jsonPath("$.conflicts[0].startTime").value("10:00"))
                .andExpect(jsonPath("$.conflicts[0].endTime").value("12:30"));
    }

    @ParameterizedTest
    @MethodSource("validationCodes")
    void everyValidationCodeIsReportedWithItsField(String field, String code) throws Exception {
        endpoint.failWith(new AgendaFieldInvalid(field, code));

        mockMvc.perform(get("/probe"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].code").value(code));
    }

    static Stream<Arguments> validationCodes() {
        return Stream.of(
                Arguments.of("date", "DAY_NOT_ALLOWED"),
                Arguments.of("title", "TITLE_NOT_ALLOWED"),
                Arguments.of("price", "PRICE_INVALID"),
                Arguments.of("place", "PLACE_REQUIRED"),
                Arguments.of("place", "PLACE_NOT_ALLOWED"),
                Arguments.of("participantCommunityIds", "PARTICIPANTS_REQUIRED"),
                Arguments.of("participantCommunityIds", "OWN_COMMUNITY_REQUIRED"),
                Arguments.of("bookingCommunityId", "HOLDER_NOT_PARTICIPANT"),
                Arguments.of("readings", "FIELD_NOT_ALLOWED"),
                Arguments.of("scope", "RECURRENCE_NOT_ALLOWED"),
                Arguments.of("startTime", "START_NOT_IN_FUTURE"),
                Arguments.of("endDate", "END_NOT_AFTER_START"));
    }

    @Test
    void logsOnlyTheCodeTheStatusTheExceptionAndTheField() throws Exception {
        endpoint.failWith(new AgendaFieldInvalid("readings", "TOO_LONG"));

        mockMvc.perform(get("/probe"));

        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.getFirst();
        assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(
                        tuple("code", "VALIDATION_FAILED"),
                        tuple("status", 422),
                        tuple("exception", "AgendaFieldInvalid"),
                        tuple("field", "readings"));
        assertThat(event.getFormattedMessage()).doesNotContain("readings", "TOO_LONG");
        assertThat(event.getThrowableProxy()).isNull();
    }

    @Test
    void logsOnlyTheCodeAndTheStatusForConflicts() throws Exception {
        endpoint.failWith(new ConvivenceMonthTaken(new EventId(UUID.randomUUID())));

        mockMvc.perform(get("/probe"));

        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(
                        tuple("code", "CONVIVENCE_MONTH_TAKEN"),
                        tuple("status", 409),
                        tuple("exception", "ConvivenceMonthTaken"));
    }
}
