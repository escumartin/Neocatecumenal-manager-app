package io.github.escumartin.neocatecumenal.agenda.domain;

import java.util.Objects;
import java.util.UUID;

public record SeriesId(UUID value) {

    public SeriesId {
        Objects.requireNonNull(value);
    }
}
