package io.github.escumartin.neocatecumenal.news.domain;

import java.util.Objects;
import java.util.UUID;

public record NewsId(UUID value) {

    public NewsId {
        Objects.requireNonNull(value);
    }
}
