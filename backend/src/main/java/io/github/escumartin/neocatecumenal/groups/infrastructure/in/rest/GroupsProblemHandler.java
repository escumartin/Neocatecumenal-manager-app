package io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsFieldInvalid;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tools.jackson.core.JacksonException;

@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "io.github.escumartin.neocatecumenal.groups")
public class GroupsProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(GroupsProblemHandler.class);

    private final ObjectProvider<MeterRegistry> meters;

    public GroupsProblemHandler(ObjectProvider<MeterRegistry> meters) {
        this.meters = meters;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> invalidArguments(MethodArgumentNotValidException exception) {
        List<Map<String, String>> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> fieldError(error.getField(), "NotNull".equals(error.getCode()) ? "REQUIRED"
                        : "INVALID_FORMAT"))
                .sorted(Comparator.comparing((Map<String, String> error) -> error.get("field"))
                        .thenComparing(error -> error.get("code")))
                .toList();
        Map<String, Object> body = body(HttpStatus.UNPROCESSABLE_CONTENT, "Datos no válidos", "VALIDATION_FAILED");
        body.put("errors", errors);
        return send(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_FAILED", body);
    }

    private static Map<String, String> fieldError(String field, String code) {
        Map<String, String> error = new LinkedHashMap<>();
        error.put("field", field);
        error.put("code", code);
        return error;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> unreadableBody(HttpMessageNotReadableException exception) {
        return invalidField(new GroupsFieldInvalid(unreadableField(exception), "INVALID_FORMAT"));
    }

    private static String unreadableField(HttpMessageNotReadableException exception) {
        if (exception.getCause() instanceof JacksonException cause && !cause.getPath().isEmpty()
                && "communityId".equals(cause.getPath().getLast().getPropertyName())) {
            return "communityId";
        }
        return "body";
    }

    @ExceptionHandler(GroupsFieldInvalid.class)
    public ResponseEntity<Map<String, Object>> invalidField(GroupsFieldInvalid exception) {
        Map<String, Object> body = body(HttpStatus.UNPROCESSABLE_CONTENT, "Datos no válidos", "VALIDATION_FAILED");
        Map<String, String> error = new LinkedHashMap<>();
        error.put("field", exception.field());
        error.put("code", exception.code());
        body.put("errors", List.of(error));
        return send(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_FAILED", body);
    }

    @ExceptionHandler(GroupsDomainException.class)
    public ResponseEntity<Map<String, Object>> domainRule(GroupsDomainException exception) {
        String code = exception.code();
        return switch (code) {
            case "FORBIDDEN" -> respond(HttpStatus.FORBIDDEN, "Acceso denegado", code);
            case "NOT_FOUND" -> respond(HttpStatus.NOT_FOUND, "Recurso no encontrado", code);
            case "UNAUTHENTICATED" -> respond(HttpStatus.UNAUTHORIZED, "Autenticación requerida", code);
            case "COMMUNITY_DEACTIVATED" -> respond(HttpStatus.CONFLICT, "La comunidad está desactivada", code);
            case "DRAW_EXPIRED" -> respond(HttpStatus.CONFLICT, "El reparto ha caducado", code);
            default -> internalError(exception);
        };
    }

    private void count(String result) {
        meters.ifAvailable(registry -> registry.counter("groups.draw", "result", result).increment());
    }

    private ResponseEntity<Map<String, Object>> respond(HttpStatus status, String title, String code) {
        return send(status, code, body(status, title, code));
    }

    private ResponseEntity<Map<String, Object>> internalError(GroupsDomainException exception) {
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        count("INTERNAL_ERROR");
        log.atError().setCause(exception).addKeyValue("code", "INTERNAL_ERROR").addKeyValue("status", status.value())
                .log("Error no controlado");
        return response(status, body(status, "Error interno", "INTERNAL_ERROR"));
    }

    private ResponseEntity<Map<String, Object>> send(HttpStatus status, String code, Map<String, Object> body) {
        count(code);
        log.atWarn().addKeyValue("code", code).addKeyValue("status", status.value())
                .log("Respuesta de error enviada");
        return response(status, body);
    }

    private static ResponseEntity<Map<String, Object>> response(HttpStatus status, Map<String, Object> body) {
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
