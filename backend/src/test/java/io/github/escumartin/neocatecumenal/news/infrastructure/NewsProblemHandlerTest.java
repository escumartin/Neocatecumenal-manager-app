package io.github.escumartin.neocatecumenal.news.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.news.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsFieldInvalid;
import io.github.escumartin.neocatecumenal.news.domain.NewsForbidden;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.infrastructure.in.rest.NewsProblemHandler;
import io.github.escumartin.neocatecumenal.news.infrastructure.in.rest.ThrowingNewsEndpoint;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class NewsProblemHandlerTest {

    private final ThrowingNewsEndpoint endpoint = new ThrowingNewsEndpoint();
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger handlerLogger = (Logger) LoggerFactory.getLogger(NewsProblemHandler.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(endpoint).setControllerAdvice(new NewsProblemHandler()).build();
        appender.start();
        handlerLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        handlerLogger.detachAppender(appender);
    }

    static Stream<Arguments> mappings() {
        return Stream.of(
                Arguments.of(new NewsNotFound(), 404, "NOT_FOUND"),
                Arguments.of(new NewsForbidden(), 403, "FORBIDDEN"),
                Arguments.of(new ConcurrentModification(), 409, "CONCURRENT_MODIFICATION"),
                Arguments.of(new ObjectOptimisticLockingFailureException(News.class, "id"), 409,
                        "CONCURRENT_MODIFICATION"));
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

    static Stream<Arguments> validationFailures() {
        return Stream.of(
                Arguments.of("communityId", "COMMUNITY_NOT_FOUND"),
                Arguments.of("communityId", "COMMUNITY_DEACTIVATED"),
                Arguments.of("communityId", "COMMUNITY_REQUIRED"),
                Arguments.of("communityId", "FIELD_NOT_ALLOWED"),
                Arguments.of("title", "REQUIRED"),
                Arguments.of("title", "TOO_LONG"),
                Arguments.of("body", "INVALID_FORMAT"));
    }

    @ParameterizedTest
    @MethodSource("validationFailures")
    void fieldFailuresAreValidationFailuresWithFieldAndCode(String field, String code) throws Exception {
        endpoint.failWith(new NewsFieldInvalid(field, code));

        mockMvc.perform(get("/probe"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].code").value(code));
    }

    @Test
    void logsOnlyTheCodeAndTheStatus() throws Exception {
        endpoint.failWith(new NewsNotFound());

        mockMvc.perform(get("/probe"));

        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(tuple("code", "NOT_FOUND"), tuple("status", 404),
                        tuple("method", "GET"));
    }

    @Test
    void validationLogsCarryNoFieldValues() throws Exception {
        endpoint.failWith(new NewsFieldInvalid("title", "TOO_LONG"));

        mockMvc.perform(get("/probe"));

        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(tuple("code", "VALIDATION_FAILED"), tuple("status", 422),
                        tuple("method", "GET"));
    }

    @Test
    void logsTheNewsIdFromThePathWhenThereIsOne() throws Exception {
        endpoint.failWith(new NewsNotFound());
        String newsId = "4d77fe61-bf8b-4a8d-b4d7-d054ce7647e1";

        mockMvc.perform(get("/probe/" + newsId));

        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                .containsExactlyInAnyOrder(tuple("code", "NOT_FOUND"), tuple("status", 404),
                        tuple("method", "GET"), tuple("newsId", newsId));
    }

    @Test
    void doesNotHandleGenericExceptions() {
        endpoint.failWith(new IllegalStateException("boom"));

        assertThatThrownBy(() -> mockMvc.perform(get("/probe"))).hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void takesPrecedenceOverTheGlobalHandlers() {
        Order order = NewsProblemHandler.class.getAnnotation(Order.class);

        assertThat(order).isNotNull();
        assertThat(order.value()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }
}
