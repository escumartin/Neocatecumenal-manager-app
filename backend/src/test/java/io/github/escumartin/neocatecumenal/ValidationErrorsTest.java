package io.github.escumartin.neocatecumenal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

class ValidationErrorsTest {

    private static MethodArgumentNotValidException failing(FieldError... errors) {
        try {
            BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "body");
            for (FieldError error : errors) {
                result.addError(error);
            }
            MethodParameter parameter = new MethodParameter(ValidationErrorsTest.class.getDeclaredMethod("failing",
                    FieldError[].class), 0);
            return new MethodArgumentNotValidException(parameter, result);
        } catch (NoSuchMethodException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static FieldError error(String field, String constraint, Object rejected) {
        return new FieldError("body", field, rejected, false, new String[] {constraint}, null, null);
    }

    private static Map<String, String> entry(String field, String code) {
        return Map.of("field", field, "code", code);
    }

    @Test
    void aMissingValueIsRequired() {
        assertThat(ValidationErrors.of(failing(error("title", "NotNull", null)), Map.of()))
                .containsExactly(entry("title", "REQUIRED"));
    }

    @Test
    void anEmptyTextBelowItsMinimumSizeIsRequired() {
        assertThat(ValidationErrors.of(failing(error("title", "Size", "")), Map.of()))
                .containsExactly(entry("title", "REQUIRED"));
    }

    @Test
    void aTextAboveItsMaximumSizeIsTooLong() {
        assertThat(ValidationErrors.of(failing(error("title", "Size", "x".repeat(200))), Map.of()))
                .containsExactly(entry("title", "TOO_LONG"));
    }

    @Test
    void anyOtherConstraintIsAnInvalidFormat() {
        assertThat(ValidationErrors.of(failing(error("date", "Pattern", "yesterday")), Map.of()))
                .containsExactly(entry("date", "INVALID_FORMAT"));
    }

    @Test
    void aPatternViolationOfAFieldWithItsOwnCodeUsesThatCode() {
        assertThat(ValidationErrors.of(failing(error("price", "Pattern", "-1")), Map.of("price", "PRICE_INVALID")))
                .containsExactly(entry("price", "PRICE_INVALID"));
    }

    @Test
    void theOwnCodeOfAFieldDoesNotAffectOtherConstraintsOrFields() {
        List<Map<String, String>> errors = ValidationErrors.of(failing(error("price", "NotNull", null),
                error("date", "Pattern", "x")), Map.of("price", "PRICE_INVALID"));

        assertThat(errors).containsExactly(entry("date", "INVALID_FORMAT"), entry("price", "REQUIRED"));
    }

    @Test
    void theErrorsAreOrderedByFieldAndThenByCode() {
        List<Map<String, String>> errors = ValidationErrors.of(failing(error("title", "Size", "x".repeat(200)),
                error("date", "NotNull", null), error("title", "Pattern", "x")), Map.of());

        assertThat(errors).containsExactly(entry("date", "REQUIRED"), entry("title", "INVALID_FORMAT"),
                entry("title", "TOO_LONG"));
    }
}
