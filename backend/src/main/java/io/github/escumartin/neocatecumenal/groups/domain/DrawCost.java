package io.github.escumartin.neocatecumenal.groups.domain;

public record DrawCost(long repeats, long recency) implements Comparable<DrawCost> {

    @Override
    public int compareTo(DrawCost other) {
        int byRepeats = Long.compare(repeats, other.repeats);
        return byRepeats != 0 ? byRepeats : Long.compare(recency, other.recency);
    }
}
