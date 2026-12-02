package io.github.escumartin.neocatecumenal.community.domain;

final class FreeText {

    private FreeText() {
    }

    static void requireClean(String value, String field) {
        if (io.github.escumartin.neocatecumenal.FreeText.hasForbiddenCharacter(value)) {
            throw new CommunityFieldInvalid(field, "INVALID_FORMAT");
        }
    }
}
