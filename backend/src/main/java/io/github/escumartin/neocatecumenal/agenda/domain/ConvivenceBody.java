package io.github.escumartin.neocatecumenal.agenda.domain;

import io.github.escumartin.neocatecumenal.FreeText;

public record ConvivenceBody(String value) {

    public static final int MAX_LENGTH = 2000;

    public ConvivenceBody {
        if (value == null || value.isBlank()) {
            throw new AgendaFieldInvalid("body", "REQUIRED");
        }
        value = value.strip();
        if (FreeText.hasControlCharacterOtherThanWhitespace(value)) {
            throw new AgendaFieldInvalid("body", "INVALID_FORMAT");
        }
        if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
            throw new AgendaFieldInvalid("body", "TOO_LONG");
        }
    }
}
