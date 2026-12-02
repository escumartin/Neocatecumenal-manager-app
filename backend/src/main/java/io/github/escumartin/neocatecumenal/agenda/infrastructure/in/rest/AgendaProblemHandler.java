package io.github.escumartin.neocatecumenal.agenda.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.ValidationErrors;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaFieldInvalid;
import io.github.escumartin.neocatecumenal.agenda.domain.AgendaForbidden;
import io.github.escumartin.neocatecumenal.agenda.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.agenda.domain.ConvivenceMonthTaken;
import io.github.escumartin.neocatecumenal.agenda.domain.EventAlreadyStarted;
import io.github.escumartin.neocatecumenal.agenda.domain.EventNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesScheduleLocked;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.VenueOccupied;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomInactive;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomNotFound;
import io.github.escumartin.neocatecumenal.agenda.domain.RoomOccupied;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = AgendaProblemHandler.class)
public class AgendaProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(AgendaProblemHandler.class);
    private static final Map<String, String> PATTERN_CODES = Map.of("price", "PRICE_INVALID");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    @ExceptionHandler(RoomInactive.class)
    public ResponseEntity<Map<String, Object>> roomInactive(Exception exception) {
        return respond(exception, HttpStatus.CONFLICT, "El salón está dado de baja", "ROOM_INACTIVE");
    }

    @ExceptionHandler(EventAlreadyStarted.class)
    public ResponseEntity<Map<String, Object>> eventAlreadyStarted(Exception exception) {
        return respond(exception, HttpStatus.CONFLICT, "El evento ya ha empezado", "EVENT_ALREADY_STARTED");
    }

    @ExceptionHandler(SeriesScheduleLocked.class)
    public ResponseEntity<Map<String, Object>> seriesScheduleLocked(Exception exception) {
        return respond(exception, HttpStatus.CONFLICT, "La fecha, la franja y el salón de una serie no se editan",
                "SERIES_SCHEDULE_LOCKED");
    }

    @ExceptionHandler(VenueInactive.class)
    public ResponseEntity<Map<String, Object>> venueInactive(Exception exception) {
        return respond(exception, HttpStatus.CONFLICT, "El lugar está dado de baja", "VENUE_INACTIVE");
    }

    @ExceptionHandler(ConcurrentModification.class)
    public ResponseEntity<Map<String, Object>> concurrentModification(Exception exception) {
        return respond(exception, HttpStatus.CONFLICT, "El evento ha cambiado mientras se editaba",
                "CONCURRENT_MODIFICATION");
    }

    @ExceptionHandler(ConvivenceMonthTaken.class)
    public ResponseEntity<Map<String, Object>> convivenceMonthTaken(ConvivenceMonthTaken exception) {
        Map<String, Object> body = body(HttpStatus.CONFLICT, "La comunidad ya tiene una Convivencia ese mes",
                "CONVIVENCE_MONTH_TAKEN");
        body.put("existingEventId", exception.existingEventId().value().toString());
        return send(exception, HttpStatus.CONFLICT, "CONVIVENCE_MONTH_TAKEN", body);
    }

    @ExceptionHandler(VenueOccupied.class)
    public ResponseEntity<Map<String, Object>> venueOccupied(VenueOccupied exception) {
        Map<String, Object> body = body(HttpStatus.CONFLICT, "El lugar está ocupado", "VENUE_OCCUPIED");
        body.put("occupiedDays", exception.dates().stream().map(LocalDate::toString).toList());
        return send(exception, HttpStatus.CONFLICT, "VENUE_OCCUPIED", body);
    }

    @ExceptionHandler({RoomNotFound.class, VenueNotFound.class, EventNotFound.class})
    public ResponseEntity<Map<String, Object>> notFound(Exception exception) {
        return respond(exception, HttpStatus.NOT_FOUND, "Recurso no encontrado", "NOT_FOUND");
    }

    @ExceptionHandler(AgendaForbidden.class)
    public ResponseEntity<Map<String, Object>> forbidden(Exception exception) {
        return respond(exception, HttpStatus.FORBIDDEN, "Acceso denegado", "FORBIDDEN");
    }

    @ExceptionHandler(UnauthenticatedException.class)
    public ResponseEntity<Map<String, Object>> unauthenticated(Exception exception) {
        return respond(exception, HttpStatus.UNAUTHORIZED, "Autenticación requerida", "UNAUTHENTICATED");
    }

    @ExceptionHandler(AgendaFieldInvalid.class)
    public ResponseEntity<Map<String, Object>> invalidField(AgendaFieldInvalid exception) {
        Map<String, Object> body = body(HttpStatus.UNPROCESSABLE_ENTITY, "Datos no válidos", "VALIDATION_FAILED");
        Map<String, String> error = new LinkedHashMap<>();
        error.put("field", exception.field());
        error.put("code", exception.code());
        body.put("errors", List.of(error));
        return send(exception, HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_FAILED", body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> invalidArguments(MethodArgumentNotValidException exception) {
        Map<String, Object> body = body(HttpStatus.UNPROCESSABLE_ENTITY, "Datos no válidos", "VALIDATION_FAILED");
        body.put("errors", ValidationErrors.of(exception, PATTERN_CODES));
        return send(exception, HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_FAILED", body);
    }

    @ExceptionHandler(RoomOccupied.class)
    public ResponseEntity<Map<String, Object>> roomOccupied(RoomOccupied exception) {
        Map<String, Object> body = body(HttpStatus.CONFLICT, "El salón está ocupado", "ROOM_OCCUPIED");
        body.put("conflicts", exception.conflicts().stream().map(conflict -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", conflict.date().toString());
            item.put("startTime", time(conflict.slot().start()));
            item.put("endTime", time(conflict.slot().end()));
            return item;
        }).toList());
        return send(exception, HttpStatus.CONFLICT, "ROOM_OCCUPIED", body);
    }

    private static String time(LocalTime time) {
        return TIME.format(time);
    }

    private ResponseEntity<Map<String, Object>> respond(Exception exception, HttpStatus status, String title,
            String code) {
        return send(exception, status, code, body(status, title, code));
    }

    private ResponseEntity<Map<String, Object>> send(Exception exception, HttpStatus status, String code,
            Map<String, Object> body) {
        var entry = log.atWarn().addKeyValue("code", code).addKeyValue("status", status.value())
                .addKeyValue("exception", exception.getClass().getSimpleName());
        if (exception instanceof AgendaFieldInvalid invalid) {
            entry = entry.addKeyValue("field", invalid.field());
        }
        entry.log("Respuesta de error enviada");
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }

    private static Map<String, Object> body(HttpStatus status, String title, String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", title);
        body.put("status", status.value());
        body.put("code", code);
        return body;
    }
}
