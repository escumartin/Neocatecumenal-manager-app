package io.github.escumartin.neocatecumenal.agenda.domain;

import io.github.escumartin.neocatecumenal.FreeText;

public record Readings(String value) {

    public static final int MAX_LENGTH = 1000;

    public Readings {
        if (value == null || value.isBlank()) {
            throw new AgendaFieldInvalid("readings", "REQUIRED");
        }
        value = value.strip();
        if (FreeText.hasControlCharacterOtherThanWhitespace(value)) {
            throw new AgendaFieldInvalid("readings", "INVALID_FORMAT");
        }
        if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
            throw new AgendaFieldInvalid("readings", "TOO_LONG");
        }
    }
}
