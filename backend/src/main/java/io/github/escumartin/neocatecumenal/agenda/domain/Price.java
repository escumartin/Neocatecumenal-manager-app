package io.github.escumartin.neocatecumenal.agenda.domain;

import java.math.BigDecimal;

public record Price(BigDecimal euros) {

    private static final BigDecimal MAXIMUM = new BigDecimal("99999.99");

    public Price {
        if (euros == null) {
            throw new AgendaFieldInvalid("price", "REQUIRED");
        }
        if (euros.signum() < 0 || euros.stripTrailingZeros().scale() > 2 || euros.compareTo(MAXIMUM) > 0) {
            throw new AgendaFieldInvalid("price", "PRICE_INVALID");
        }
    }
}
