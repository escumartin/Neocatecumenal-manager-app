package io.github.escumartin.neocatecumenal.agenda.application.port.in;

import io.github.escumartin.neocatecumenal.agenda.domain.EventContentFields;
import io.github.escumartin.neocatecumenal.agenda.domain.EventTitle;
import io.github.escumartin.neocatecumenal.agenda.domain.SeriesScheduleClaim;
import java.util.Objects;

public record EditSeriesTextsCommand(long version, EventTitle title, EventContentFields content,
        SeriesScheduleClaim claim) {

    public EditSeriesTextsCommand {
        Objects.requireNonNull(title);
        Objects.requireNonNull(content);
        Objects.requireNonNull(claim);
    }
}
