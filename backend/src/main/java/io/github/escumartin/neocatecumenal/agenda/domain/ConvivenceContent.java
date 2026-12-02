package io.github.escumartin.neocatecumenal.agenda.domain;

import java.util.Objects;

public final class ConvivenceContent implements EventContent {

    private final ConvivenceBody body;
    private final Price price;

    private ConvivenceContent(ConvivenceBody body, Price price) {
        this.body = body;
        this.price = price;
    }

    public static ConvivenceContent of(ConvivenceBody body, Price price) {
        if (body == null) {
            throw new AgendaFieldInvalid("body", "REQUIRED");
        }
        if (price == null) {
            throw new AgendaFieldInvalid("price", "REQUIRED");
        }
        return new ConvivenceContent(body, price);
    }

    public static ConvivenceContent restore(ConvivenceBody body, Price price) {
        return new ConvivenceContent(body, price);
    }

    public ConvivenceBody body() {
        return body;
    }

    public Price price() {
        return price;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ConvivenceContent that && Objects.equals(body, that.body)
                && Objects.equals(price, that.price);
    }

    @Override
    public int hashCode() {
        return Objects.hash(body, price);
    }
}
