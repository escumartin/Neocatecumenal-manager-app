package io.github.escumartin.neocatecumenal.groups.application.port.in;

import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import java.util.Objects;
import java.util.Optional;

public record GeneratedDraw(Draw draw, Optional<String> drawToken) {

    public GeneratedDraw {
        Objects.requireNonNull(draw);
        Objects.requireNonNull(drawToken);
    }
}
