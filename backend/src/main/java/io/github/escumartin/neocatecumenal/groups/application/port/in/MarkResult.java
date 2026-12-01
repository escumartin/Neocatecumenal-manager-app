package io.github.escumartin.neocatecumenal.groups.application.port.in;

import java.util.Objects;

public record MarkResult(UsedDrawView draw, boolean created) {

    public MarkResult {
        Objects.requireNonNull(draw);
    }
}
