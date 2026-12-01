package io.github.escumartin.neocatecumenal.community.infrastructure.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.domain.Community;
import io.github.escumartin.neocatecumenal.community.domain.CommunityId;
import io.github.escumartin.neocatecumenal.community.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import io.github.escumartin.neocatecumenal.community.domain.PersonName;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class MemberSpousePersistenceIT {

    private static final Instant NOW = Instant.parse("2026-11-25T10:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MemberRepository members;

    @Autowired
    private CommunityRepository communities;

    @Autowired
    private JdbcTemplate jdbc;

    private Community community;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate community_contact_consent, community_member, community, identity_session, "
                + "identity_user, identity_community cascade");
        community = communities.save(Community.create(new CommunityId(UUID.randomUUID()), new CommunityNumber(1),
                Optional.empty()));
    }

    private Member saved(String given) {
        return members.save(Member.register(new MemberId(UUID.randomUUID()), community,
                PersonName.of(given, "Pérez"), Optional.empty(), Optional.empty(), NOW));
    }

    private void rawSpouse(Member member, Member spouse) {
        jdbc.update("update community_member set spouse_id = ? where id = ?", spouse.id().value(),
                member.id().value());
    }

    private Optional<MemberId> spouseOf(Member member) {
        return members.findById(member.id()).orElseThrow().spouse();
    }

    private Member restoredWithSpouse(Member member, Member spouse) {
        return Member.restore(member.id(), member.communityId(), member.name(), Map.of(), List.of(),
                Optional.empty(), Optional.of(spouse.id()));
    }

    @Test
    void aReciprocalLinkInTheSameCommunityIsReadOnBothSides() {
        Member ana = saved("Ana");
        Member luis = saved("Luis");
        rawSpouse(ana, luis);
        rawSpouse(luis, ana);

        assertThat(spouseOf(ana)).contains(luis.id());
        assertThat(spouseOf(luis)).contains(ana.id());
        assertThat(members.findByCommunity(community.id())).extracting(member -> member.spouse().isPresent())
                .containsExactly(true, true);
    }

    @Test
    void aLinkWithoutReciprocityIsReadAsSingle() {
        Member ana = saved("Ana");
        Member luis = saved("Luis");
        rawSpouse(ana, luis);

        assertThat(spouseOf(ana)).isEmpty();
        assertThat(members.findByCommunity(community.id())).allSatisfy(member -> assertThat(member.spouse()).isEmpty());
    }

    @Test
    void aLinkCrossingCommunitiesIsReadAsSingle() {
        Community other = communities.save(Community.create(new CommunityId(UUID.randomUUID()),
                new CommunityNumber(2), Optional.empty()));
        Member ana = saved("Ana");
        Member luis = members.save(Member.register(new MemberId(UUID.randomUUID()), other,
                PersonName.of("Luis", "Pérez"), Optional.empty(), Optional.empty(), NOW));
        rawSpouse(ana, luis);
        rawSpouse(luis, ana);

        assertThat(spouseOf(ana)).isEmpty();
        assertThat(members.lock(luis.id()).orElseThrow().spouse()).isEmpty();
    }

    @Test
    void savingAMemberPersistsTheValidatedSpouse() {
        Member ana = saved("Ana");
        Member luis = saved("Luis");

        members.save(restoredWithSpouse(ana, luis));
        members.save(restoredWithSpouse(luis, ana));

        assertThat(jdbc.queryForObject("select spouse_id from community_member where id = ?", UUID.class,
                ana.id().value())).isEqualTo(luis.id().value());
        assertThat(spouseOf(ana)).contains(luis.id());
    }

    @Test
    void savingASingleMemberClearsAStaleLink() {
        Member ana = saved("Ana");
        Member luis = saved("Luis");
        rawSpouse(ana, luis);

        members.save(members.findById(ana.id()).orElseThrow());

        assertThat(jdbc.queryForObject("select spouse_id from community_member where id = ?", UUID.class,
                ana.id().value())).isNull();
    }

    @Test
    void clearingReferencesRemovesTheLinkOfBothSides() {
        Member ana = saved("Ana");
        Member luis = saved("Luis");
        rawSpouse(ana, luis);
        rawSpouse(luis, ana);

        members.clearSpouseReferencesTo(ana.id());

        assertThat(jdbc.queryForObject("select count(*) from community_member where spouse_id is not null",
                Integer.class)).isZero();
    }

    @Test
    void clearingReferencesRemovesAStaleLinkPointingToTheMember() {
        Member ana = saved("Ana");
        Member eva = saved("Eva");
        rawSpouse(eva, ana);

        members.clearSpouseReferencesTo(ana.id());

        assertThat(jdbc.queryForObject("select count(*) from community_member where spouse_id is not null",
                Integer.class)).isZero();
    }

    @Test
    void clearingReferencesLeavesUnrelatedLinksAlone() {
        Member ana = saved("Ana");
        Member luis = saved("Luis");
        Member eva = saved("Eva");
        Member mateo = saved("Mateo");
        rawSpouse(eva, mateo);
        rawSpouse(mateo, eva);

        members.clearSpouseReferencesTo(ana.id());

        assertThat(spouseOf(eva)).contains(mateo.id());
        assertThat(luis.id()).isNotNull();
    }
}
