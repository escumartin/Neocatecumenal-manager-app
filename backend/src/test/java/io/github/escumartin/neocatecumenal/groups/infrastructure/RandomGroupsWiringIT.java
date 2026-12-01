package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.application.port.in.GenerateRandomGroups;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.GroupMember;
import io.github.escumartin.neocatecumenal.groups.domain.Requesters;
import io.github.escumartin.neocatecumenal.groups.domain.RequesterRole;
import io.github.escumartin.neocatecumenal.groups.domain.SplitMode;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class RandomGroupsWiringIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    @Qualifier("groupsRandomGenerators")
    private Supplier<RandomGenerator> randoms;

    @Autowired
    private GenerateRandomGroups generateRandomGroups;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @Autowired
    private SessionRepository sessions;

    @Autowired
    private SessionTokenIssuer tokens;

    @Test
    void theProductionGeneratorsAreFreshSplittableGeneratorsPerSearch() {
        assertThat(randoms.get()).isNotSameAs(randoms.get());
        assertThat(randoms.get().getClass().getSimpleName()).isEqualTo("L64X128MixRandom");
    }

    @Test
    void theWiredUseCaseDrawsTheRealCommunityMembers() {
        GroupsApiFixture fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        UUID home = fixture.community(1);
        fixture.member(home, "Ana", "Pérez");
        fixture.member(home, "Luis", null);
        fixture.member(home, "Eva", "Ruiz");

        Draw draw = generateRandomGroups.generate(Requesters.of(RequesterRole.REGISTERED, home), Optional.empty(),
                new GroupCount(2), SplitMode.KEEP_COUPLES).draw();

        assertThat(draw.groups().stream().flatMap(group -> group.members().stream()).map(GroupMember::givenName))
                .containsExactlyInAnyOrder("Ana", "Luis", "Eva");
    }
}
