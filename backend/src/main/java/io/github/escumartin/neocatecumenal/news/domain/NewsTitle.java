package io.github.escumartin.neocatecumenal.news.domain;

import io.github.escumartin.neocatecumenal.FreeText;
import java.text.Normalizer;

public record NewsTitle(String value) {

    public static final int MAX_LENGTH = 120;

    public NewsTitle {
        if (value == null || value.isBlank()) {
            throw new NewsFieldInvalid("title", "REQUIRED");
        }
        value = Normalizer.normalize(value, Normalizer.Form.NFC).strip();
        if (FreeText.hasForbiddenCharacter(value)) {
            throw new NewsFieldInvalid("title", "INVALID_FORMAT");
        }
        if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
            throw new NewsFieldInvalid("title", "TOO_LONG");
        }
    }
}
