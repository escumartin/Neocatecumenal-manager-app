package io.github.escumartin.neocatecumenal.groups.domain;

import java.util.Objects;
import java.util.Optional;

public record GroupMember(MemberRef id, String givenName, Optional<String> surnames, Optional<MemberRef> spouse) {

    public GroupMember {
        Objects.requireNonNull(id);
        if (givenName == null || givenName.isBlank()) {
            throw new GroupsDomainException("INVALID_MEMBER");
        }
        surnames = surnames.filter(value -> !value.isBlank());
        if (spouse.filter(id::equals).isPresent()) {
            throw new GroupsDomainException("INVALID_MEMBER");
        }
    }
}
