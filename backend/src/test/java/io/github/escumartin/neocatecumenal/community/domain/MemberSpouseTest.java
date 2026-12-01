package io.github.escumartin.neocatecumenal.community.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MemberSpouseTest {

    private static final CommunityId COMMUNITY = new CommunityId(UUID.randomUUID());
    private static final PersonName NAME = PersonName.of("Ana", "Pérez");

    @Test
    void aNewMemberIsSingle() {
        Community community = Community.restore(COMMUNITY, new CommunityNumber(4), Optional.empty(),
                CommunityStatus.ACTIVE, Optional.empty());

        Member member = Member.register(new MemberId(UUID.randomUUID()), community, NAME, Optional.empty(),
                Optional.empty(), Instant.parse("2026-11-25T10:00:00Z"));

        assertThat(member.spouse()).isEmpty();
    }

    @Test
    void aRestoredMemberKeepsTheSpouseGivenByTheAdapter() {
        MemberId spouse = new MemberId(UUID.randomUUID());

        Member member = Member.restore(new MemberId(UUID.randomUUID()), COMMUNITY, NAME, Map.of(), List.of(),
                Optional.empty(), Optional.of(spouse));

        assertThat(member.spouse()).contains(spouse);
    }

    @Test
    void aRestoredMemberWithoutSpouseIsSingle() {
        Member member = Member.restore(new MemberId(UUID.randomUUID()), COMMUNITY, NAME, Map.of(), List.of(),
                Optional.empty(), Optional.empty());

        assertThat(member.spouse()).isEmpty();
    }

    @Test
    void theOlderRestoreSignatureYieldsASingleMember() {
        Member member = Member.restore(new MemberId(UUID.randomUUID()), COMMUNITY, NAME, Map.of(), List.of(),
                Optional.empty());

        assertThat(member.spouse()).isEmpty();
    }
}
