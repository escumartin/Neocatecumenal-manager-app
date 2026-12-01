package io.github.escumartin.neocatecumenal.community.application.port.in;

import io.github.escumartin.neocatecumenal.community.domain.Member;
import java.util.Objects;
import java.util.Optional;

public record MemberView(Member member, boolean responsible, Optional<Member> spouse) {

    public MemberView {
        Objects.requireNonNull(member);
        Objects.requireNonNull(spouse);
    }

    public MemberView(Member member, boolean responsible) {
        this(member, responsible, Optional.empty());
    }
}
