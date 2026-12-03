package io.github.escumartin.neocatecumenal.news.domain;

public class NewsFieldInvalid extends RuntimeException {

    private final String field;
    private final String code;

    public NewsFieldInvalid(String field, String code) {
        this.field = field;
        this.code = code;
    }

    public String field() {
        return field;
    }

    public String code() {
        return code;
    }
}
