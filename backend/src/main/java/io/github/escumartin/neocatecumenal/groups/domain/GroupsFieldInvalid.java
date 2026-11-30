package io.github.escumartin.neocatecumenal.groups.domain;

public class GroupsFieldInvalid extends GroupsDomainException {

    private final String field;

    public GroupsFieldInvalid(String field, String code) {
        super(code);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
