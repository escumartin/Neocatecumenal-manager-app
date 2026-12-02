package io.github.escumartin.neocatecumenal;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

public final class ValidationErrors {

    private ValidationErrors() {
    }

    public static List<Map<String, String>> of(MethodArgumentNotValidException exception,
            Map<String, String> patternCodesByField) {
        return exception.getBindingResult().getFieldErrors().stream()
                .map(error -> entry(error.getField(), codeOf(error, patternCodesByField)))
                .sorted(Comparator.comparing((Map<String, String> entry) -> entry.get("field"))
                        .thenComparing(entry -> entry.get("code")))
                .toList();
    }

    private static String codeOf(FieldError error, Map<String, String> patternCodesByField) {
        return switch (String.valueOf(error.getCode())) {
            case "NotNull" -> "REQUIRED";
            case "Size" -> error.getRejectedValue() instanceof String value && value.isEmpty() ? "REQUIRED"
                    : "TOO_LONG";
            case "Pattern" -> patternCodesByField.getOrDefault(error.getField(), "INVALID_FORMAT");
            default -> "INVALID_FORMAT";
        };
    }

    private static Map<String, String> entry(String field, String code) {
        Map<String, String> entry = new LinkedHashMap<>();
        entry.put("field", field);
        entry.put("code", code);
        return entry;
    }
}
