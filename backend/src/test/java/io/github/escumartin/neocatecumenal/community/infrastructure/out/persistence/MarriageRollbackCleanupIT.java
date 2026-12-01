package io.github.escumartin.neocatecumenal.community.infrastructure.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.community.application.port.in.DissolveMarriage;
import io.github.escumartin.neocatecumenal.community.application.port.in.RegisterMarriage;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityRepository;
import io.github.escumartin.neocatecumenal.community.application.port.out.MemberRepository;
import io.github.escumartin.neocatecumenal.community.domain.Actor;
import io.github.escumartin.neocatecumenal.community.domain.ActorRole;
import io.github.escumartin.neocatecumenal.community.domain.Community;
import io.github.escumartin.neocatecumenal.community.domain.CommunityId;
import io.github.escumartin.neocatecumenal.community.domain.CommunityNumber;
import io.github.escumartin.neocatecumenal.community.domain.Member;
import io.github.escumartin.neocatecumenal.community.domain.MemberId;
import io.github.escumartin.neocatecumenal.community.domain.PersonName;
import io.github.escumartin.neocatecumenal.community.domain.UserId;
import java.time.Instant;
import java.util.List;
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
class MarriageRollbackCleanupIT {

    private static final Instant NOW = Instant.parse("2026-11-25T10:00:00Z");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MemberRepository members;

    @Autowired
    private CommunityRepository communities;

    @Autowired
    private RegisterMarriage registerMarriage;

    @Autowired
    private DissolveMarriage dissolveMarriage;

    @Autowired
    private JdbcTemplate jdbc;

    private Community origin;
    private Community destination;
    private Actor administrator;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate community_contact_consent, community_member, community, identity_session, "
                + "identity_user, identity_community cascade");
        origin = communities.save(Community.create(new CommunityId(UUID.randomUUID()), new CommunityNumber(1),
                Optional.empty()));
        destination = communities.save(Community.create(new CommunityId(UUID.randomUUID()), new CommunityNumber(2),
                Optional.empty()));
        administrator = new Actor(new UserId(UUID.randomUUID()), ActorRole.ADMINISTRATOR, origin.id());
    }

    private Member saved(Community community, String given) {
        return members.save(Member.register(new MemberId(UUID.randomUUID()), community,
                PersonName.of(given, "Pérez"), Optional.empty(), Optional.empty(), NOW));
    }

    private void previousBackendMoves(Member member, Community community) {
        jdbc.update("update community_member set community_id = ? where id = ?", community.id().value(),
                member.id().value());
    }

    private List<UUID> referencesTo(Member member) {
        return jdbc.queryForList("select id from community_member where spouse_id = ?", UUID.class,
                member.id().value());
    }

    @Test
    void marryingAfterAPreviousBackendMovedAMarriedMemberLeavesNoStaleReference() {
        Member ana = saved(origin, "Ana");
        Member luis = saved(origin, "Luis");
        Member eva = saved(origin, "Eva");
        Member pepe = saved(destination, "Pepe");
        registerMarriage.register(administrator, ana.id(), luis.id());
        previousBackendMoves(ana, destination);

        registerMarriage.register(administrator, luis.id(), eva.id());
        registerMarriage.register(administrator, ana.id(), pepe.id());

        assertThat(referencesTo(luis)).containsExactly(eva.id().value());
        assertThat(referencesTo(ana)).containsExactly(pepe.id().value());
        assertThat(members.findById(luis.id()).orElseThrow().spouse()).contains(eva.id());
        assertThat(members.findById(ana.id()).orElseThrow().spouse()).contains(pepe.id());
    }

    @Test
    void aMovedMemberWithAStaleLinkReadsAsSingleOnBothSides() {
        Member ana = saved(origin, "Ana");
        Member luis = saved(origin, "Luis");
        registerMarriage.register(administrator, ana.id(), luis.id());

        previousBackendMoves(ana, destination);

        assertThat(members.findById(ana.id()).orElseThrow().spouse()).isEmpty();
        assertThat(members.findById(luis.id()).orElseThrow().spouse()).isEmpty();
    }

    @Test
    void savingAMemberPersistsOnlyTheValidatedSpouse() {
        Member ana = saved(origin, "Ana");
        Member luis = saved(origin, "Luis");
        registerMarriage.register(administrator, ana.id(), luis.id());
        previousBackendMoves(ana, destination);

        members.save(members.findById(luis.id()).orElseThrow());

        assertThat(jdbc.queryForObject("select spouse_id from community_member where id = ?", UUID.class,
                luis.id().value())).isNull();
    }

    @Test
    void dissolvingAMarriageLeavesNoReferenceToEitherMember() {
        Member ana = saved(origin, "Ana");
        Member luis = saved(origin, "Luis");
        registerMarriage.register(administrator, ana.id(), luis.id());

        dissolveMarriage.dissolve(administrator, luis.id());

        assertThat(referencesTo(ana)).isEmpty();
        assertThat(referencesTo(luis)).isEmpty();
    }
}
