package io.github.escumartin.neocatecumenal.groups.domain;

public record GroupCount(int value) {

    public static final int MIN = 2;
    public static final int MAX = 20;

    public GroupCount {
        if (value < MIN || value > MAX) {
            throw new GroupsFieldInvalid("groupCount", "INVALID_FORMAT");
        }
    }
}
