package io.github.escumartin.neocatecumenal.groups.domain;

public class GroupsDomainException extends RuntimeException {

    private final String code;

    public GroupsDomainException(String code) {
        super(code);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
