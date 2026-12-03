package io.github.escumartin.neocatecumenal.news.domain;

import io.github.escumartin.neocatecumenal.FreeText;
import java.text.Normalizer;

public record NewsBody(String value) {

    public static final int MAX_LENGTH = 4000;

    public NewsBody {
        if (value == null || value.isBlank()) {
            throw new NewsFieldInvalid("body", "REQUIRED");
        }
        value = Normalizer.normalize(value, Normalizer.Form.NFC).replace("\r\n", "\n").replace('\r', '\n').strip();
        if (FreeText.hasControlCharacterOtherThanWhitespace(value)) {
            throw new NewsFieldInvalid("body", "INVALID_FORMAT");
        }
        if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
            throw new NewsFieldInvalid("body", "TOO_LONG");
        }
    }
}
