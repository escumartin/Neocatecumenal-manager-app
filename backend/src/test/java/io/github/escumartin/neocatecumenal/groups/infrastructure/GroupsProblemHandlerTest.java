package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsFieldInvalid;
import io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest.GroupsProblemHandler;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.Ordered;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.core.annotation.Order;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

class GroupsProblemHandlerTest {

    @RestController
    static class ThrowingController {

        @GetMapping("/test/domain/{code}")
        String domain(@PathVariable String code) {
            throw new GroupsDomainException(code);
        }

        @GetMapping("/test/field")
        String field() {
            throw new GroupsFieldInvalid("communityId", "REQUIRED");
        }

    }

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Logger rootLogger;
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GroupsProblemHandler(
                new StaticListableBeanFactory(Map.of("meters", meters)).getBeanProvider(MeterRegistry.class))).build();
        rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender.start();
        rootLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        rootLogger.detachAppender(appender);
        appender.stop();
    }

    @ParameterizedTest
    @CsvSource({"FORBIDDEN,403", "NOT_FOUND,404", "COMMUNITY_DEACTIVATED,409", "UNAUTHENTICATED,401",
            "DRAW_EXPIRED,409"})
    void domainCodesMapToTheirStatusWithAProblemBody(String code, int status) throws Exception {
        mockMvc.perform(get("/test/domain/" + code))
                .andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.status").value(status));
    }

    @Test
    void anInvalidFieldIsAValidationFailureWithOneFieldAndOneCode() throws Exception {
        mockMvc.perform(get("/test/field"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("communityId"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
    }

    @Test
    void anUnknownDomainCodeIsAnInternalErrorWithoutLeakingItsMessage() throws Exception {
        mockMvc.perform(get("/test/domain/SOMETHING_ELSE"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    @Test
    void theUnexpectedErrorLogCarriesTheException() throws Exception {
        mockMvc.perform(get("/test/domain/SOMETHING_ELSE")).andExpect(status().isInternalServerError());

        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(ch.qos.logback.classic.Level.ERROR);
            assertThat(event.getThrowableProxy()).isNotNull();
        });
    }

    @ParameterizedTest
    @CsvSource({"FORBIDDEN", "NOT_FOUND", "COMMUNITY_DEACTIVATED", "UNAUTHENTICATED", "DRAW_EXPIRED",
            "SOMETHING_ELSE"})
    void everyFailedDrawIsCountedWithItsClosedResultCode(String code) throws Exception {
        mockMvc.perform(get("/test/domain/" + code));

        String expected = code.equals("SOMETHING_ELSE") ? "INTERNAL_ERROR" : code;
        assertThat(meters.get("groups.draw").tag("result", expected).counter().count()).isEqualTo(1.0);
        assertThat(meters.get("groups.draw").counters()).hasSize(1)
                .allSatisfy(counter -> assertThat(counter.getId().getTags()).hasSize(1));
    }

    @Test
    void aFailedValidationIsCountedAsValidationFailed() throws Exception {
        mockMvc.perform(get("/test/field"));

        assertThat(meters.get("groups.draw").tag("result", "VALIDATION_FAILED").counter().count()).isEqualTo(1.0);
    }

    @Test
    void theLogCarriesOnlyTheCodeAndTheStatus() throws Exception {
        mockMvc.perform(get("/test/domain/FORBIDDEN")).andExpect(status().isForbidden());
        mockMvc.perform(get("/test/field")).andExpect(status().isUnprocessableContent());

        assertThat(appender.list).isNotEmpty();
        assertThat(appender.list).allSatisfy(event -> {
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key)
                    .contains("code", "status")
                    .doesNotContain("field", "groupCount", "communityId");
            assertThat(event.getFormattedMessage()).doesNotContain("communityId", "groupCount");
        });
    }

    @ParameterizedTest
    @CsvSource({"DRAW_EXPIRED,409", "NOT_FOUND,404", "COMMUNITY_DEACTIVATED,409", "FORBIDDEN,403"})
    void theLogOfAnErrorCarriesOnlyTheCodeAndTheStatusAndNoOtherData(String code, int status) throws Exception {
        mockMvc.perform(get("/test/domain/" + code)).andExpect(status().is(status));

        assertThat(appender.list).hasSize(1).allSatisfy(event -> {
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key).containsExactlyInAnyOrder("code",
                    "status");
            assertThat(event.getKeyValuePairs()).extracting(pair -> String.valueOf(pair.value))
                    .containsExactlyInAnyOrder(code, String.valueOf(status));
            assertThat(event.getArgumentArray()).isNull();
        });
    }

    @Test
    void aMissingUsedDrawAnswersTheSameBodyWhoeverAsksAndWhateverTheReason() throws Exception {
        String first = mockMvc.perform(get("/test/domain/NOT_FOUND")).andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(get("/test/domain/NOT_FOUND")).andReturn().getResponse()
                .getContentAsString();

        assertThat(first).isEqualTo(second).doesNotContain("detail");
    }

    @Test
    void onlyTheGroupsExceptionsAreHandled() {
        assertThat(Arrays.stream(GroupsProblemHandler.class.getDeclaredMethods())
                .map(method -> method.getAnnotation(ExceptionHandler.class))
                .filter(Objects::nonNull)
                .flatMap(handler -> Arrays.stream(handler.value())))
                .containsExactlyInAnyOrder(GroupsFieldInvalid.class, GroupsDomainException.class,
                        HttpMessageNotReadableException.class, MethodArgumentNotValidException.class);
    }

    @Test
    void theAdviceIsScopedToTheGroupsPackageWithTopPrecedence() {
        RestControllerAdvice advice = GroupsProblemHandler.class.getAnnotation(RestControllerAdvice.class);

        assertThat(advice.basePackages()).containsExactly("io.github.escumartin.neocatecumenal.groups");
        assertThat(GroupsProblemHandler.class.getAnnotation(Order.class).value()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }
}
