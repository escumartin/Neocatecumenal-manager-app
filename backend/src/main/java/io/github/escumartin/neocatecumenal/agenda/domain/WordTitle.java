package io.github.escumartin.neocatecumenal.agenda.domain;

import java.util.Set;

public final class WordTitle {

    private static final Set<String> ALLOWED = Set.of("palabra", "penitencial");

    private WordTitle() {
    }

    public static void require(EventTitle title) {
        if (!ALLOWED.contains(title.value().toLowerCase())) {
            throw new AgendaFieldInvalid("title", "TITLE_NOT_ALLOWED");
        }
    }
}
