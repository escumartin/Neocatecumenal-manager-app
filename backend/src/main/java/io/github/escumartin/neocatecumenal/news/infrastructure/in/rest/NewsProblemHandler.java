package io.github.escumartin.neocatecumenal.news.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.ValidationErrors;
import io.github.escumartin.neocatecumenal.news.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.news.domain.NewsFieldInvalid;
import io.github.escumartin.neocatecumenal.news.domain.NewsForbidden;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.HandlerMapping;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = NewsProblemHandler.class)
public class NewsProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(NewsProblemHandler.class);
    private static final String NEWS_ID_VARIABLE = "newsId";

    @ExceptionHandler(NewsNotFound.class)
    public ResponseEntity<Map<String, Object>> notFound(HttpServletRequest request) {
        return respond(request, HttpStatus.NOT_FOUND, "Recurso no encontrado", "NOT_FOUND");
    }

    @ExceptionHandler(NewsForbidden.class)
    public ResponseEntity<Map<String, Object>> forbidden(HttpServletRequest request) {
        return respond(request, HttpStatus.FORBIDDEN, "Acceso denegado", "FORBIDDEN");
    }

    @ExceptionHandler(ConcurrentModification.class)
    public ResponseEntity<Map<String, Object>> concurrentModification(HttpServletRequest request) {
        return respond(request, HttpStatus.CONFLICT, "La noticia ha cambiado mientras se editaba", "CONCURRENT_MODIFICATION");
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> optimisticLockFailure(HttpServletRequest request) {
        return concurrentModification(request);
    }

    @ExceptionHandler(NewsFieldInvalid.class)
    public ResponseEntity<Map<String, Object>> invalidField(NewsFieldInvalid exception,
            HttpServletRequest request) {
        Map<String, String> error = new LinkedHashMap<>();
        error.put("field", exception.field());
        error.put("code", exception.code());
        return validationFailed(request, List.of(error));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> invalidArguments(MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        return validationFailed(request, ValidationErrors.of(exception, Map.of()));
    }

    private ResponseEntity<Map<String, Object>> validationFailed(HttpServletRequest request, Object errors) {
        Map<String, Object> body = body(HttpStatus.UNPROCESSABLE_ENTITY, "Datos no válidos", "VALIDATION_FAILED");
        body.put("errors", errors);
        return send(request, HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_FAILED", body);
    }

    private ResponseEntity<Map<String, Object>> respond(HttpServletRequest request, HttpStatus status, String title,
            String code) {
        return send(request, status, code, body(status, title, code));
    }

    private ResponseEntity<Map<String, Object>> send(HttpServletRequest request, HttpStatus status, String code,
            Map<String, Object> body) {
        LoggingEventBuilder event = log.atWarn().addKeyValue("code", code).addKeyValue("status", status.value())
                .addKeyValue("method", request.getMethod());
        newsId(request).ifPresent(newsId -> event.addKeyValue("newsId", newsId));
        event.log("Respuesta de error enviada");
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }

    private static Optional<String> newsId(HttpServletRequest request) {
        Object variables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (variables instanceof Map<?, ?> map && map.get(NEWS_ID_VARIABLE) instanceof String newsId) {
            return Optional.of(newsId);
        }
        return Optional.empty();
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
