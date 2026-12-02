package io.github.escumartin.neocatecumenal.agenda.domain;

public record WordContent(Readings readings, SeriesId seriesId) implements EventContent {
}
