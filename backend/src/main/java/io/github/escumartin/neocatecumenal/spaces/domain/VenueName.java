package io.github.escumartin.neocatecumenal.spaces.domain;

import io.github.escumartin.neocatecumenal.FreeText;

public record VenueName(String value) {

    public static final int MAX_LENGTH = 80;

    public VenueName {
        if (value == null || value.isBlank()) {
            throw new SpacesFieldInvalid("name", "REQUIRED");
        }
        value = value.strip();
        if (FreeText.hasForbiddenCharacter(value)) {
            throw new SpacesFieldInvalid("name", "INVALID_FORMAT");
        }
        if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
            throw new SpacesFieldInvalid("name", "TOO_LONG");
        }
    }

    public boolean sameAs(VenueName other) {
        return value.equalsIgnoreCase(other.value);
    }
}
