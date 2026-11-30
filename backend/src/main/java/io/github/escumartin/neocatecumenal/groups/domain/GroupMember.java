package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Optional;

public record GroupMember(String givenName, Optional<String> surnames) {

    public GroupMember {
        if (givenName == null || givenName.isBlank()) {
            throw new GroupsDomainException("INVALID_MEMBER");
        }
        surnames = surnames.filter(value -> !value.isBlank());
    }
}
