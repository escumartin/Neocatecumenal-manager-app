package io.github.escumartin.neocatecumenal.community.domain;

public class StaleCounterpart extends RuntimeException {

    public StaleCounterpart() {
        super("STALE_COUNTERPART");
    }
}
