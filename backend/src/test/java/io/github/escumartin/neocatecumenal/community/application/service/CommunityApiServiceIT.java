package io.github.escumartin.neocatecumenal.community.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.community.CommunityApi;
import io.github.escumartin.neocatecumenal.community.CommunityRoster;
import io.github.escumartin.neocatecumenal.community.RosterMember;
import io.github.escumartin.neocatecumenal.identity.TestUsers;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.AccessId;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityId;
import io.github.escumartin.neocatecumenal.identity.domain.DisplayName;
import io.github.escumartin.neocatecumenal.identity.domain.PasswordHash;
import io.github.escumartin.neocatecumenal.identity.domain.PrivacyConsent;
import io.github.escumartin.neocatecumenal.identity.domain.UserId;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class CommunityApiServiceIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(700000);

    @Autowired
    private CommunityApi communityApi;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate booking_status_change, booking, booking_request, room, event, "
                + "community_contact_consent, community_member, community, identity_login_pair_throttle, "
                + "identity_login_ip_throttle, identity_session, identity_user, identity_community cascade");
    }

    private UUID community(int number, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into identity_community (id, number, active) values (?, ?, ?)", id, number, active);
        jdbc.update("insert into community (id, number, status, version) values (?, ?, ?, 0)", id, number,
                active ? "ACTIVE" : "DEACTIVATED");
        return id;
    }

    private UUID member(UUID communityId, String givenName, String surnames) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into community_member (id, community_id, given_name, surnames, version) "
                + "values (?, ?, ?, ?, 0)", id, communityId, givenName, surnames);
        return id;
    }

    private UUID user(UUID communityId) {
        return users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), UserRole.REGISTERED,
                new CommunityId(communityId), new PasswordHash("{argon2}hash"), false,
                new PrivacyConsent("v1", Instant.now()))).id().value();
    }

    private static List<String> names(CommunityRoster roster) {
        return roster.members().stream().map(RosterMember::givenName).toList();
    }

    private void marry(UUID first, UUID second) {
        jdbc.update("update community_member set spouse_id = ? where id = ?", second, first);
        jdbc.update("update community_member set spouse_id = ? where id = ?", first, second);
    }

    @Test
    void membersComeInDirectoryOrderBySurnamesThenGivenNameAndSurnamelessByGivenName() {
        UUID home = community(1, true);
        member(home, "Luis", "Zapata");
        member(home, "Ana", "Pérez");
        member(home, "Beatriz", null);
        member(home, "Carlos", "Álvarez");
        member(home, "Zoe", "Pérez");

        CommunityRoster roster = communityApi.roster(home).orElseThrow();

        assertThat(names(roster)).containsExactly("Carlos", "Beatriz", "Ana", "Zoe", "Luis");
        assertThat(roster.members().get(0).surnames()).contains("Álvarez");
        assertThat(roster.active()).isTrue();
    }

    @Test
    void aDeactivatedCommunityIsReturnedInactiveWithItsMembers() {
        UUID closed = community(2, false);
        UUID ana = member(closed, "Ana", "Pérez");

        CommunityRoster roster = communityApi.roster(closed).orElseThrow();

        assertThat(roster.active()).isFalse();
        assertThat(roster.members()).containsExactly(new RosterMember(ana, "Ana", Optional.of("Pérez"),
                Optional.empty()));
    }

    @Test
    void anUnknownCommunityIsEmpty() {
        assertThat(communityApi.roster(UUID.randomUUID())).isEmpty();
    }

    @Test
    void homonymousMembersAreKeptAsTwoRowsWithDifferentIds() {
        UUID home = community(3, true);
        UUID first = member(home, "Eva", "Ruiz");
        UUID second = member(home, "Eva", "Ruiz");

        assertThat(communityApi.roster(home).orElseThrow().members()).extracting(RosterMember::id)
                .containsExactlyInAnyOrder(first, second);
    }

    @Test
    void aMemberWithoutSurnamesHasEmptySurnames() {
        UUID home = community(4, true);
        member(home, "Mateo", null);

        assertThat(communityApi.roster(home).orElseThrow().members().get(0).surnames()).isEmpty();
    }

    @Test
    void membersWithoutAUserAreIncludedAndUsersWithoutAMemberAreNot() {
        UUID home = community(5, true);
        UUID linked = member(home, "Ana", "Pérez");
        member(home, "Luis", "Zapata");
        UUID linkedUser = user(home);
        user(home);
        jdbc.update("update community_member set user_id = ? where id = ?", linkedUser, linked);

        assertThat(names(communityApi.roster(home).orElseThrow())).containsExactly("Ana", "Luis");
    }

    @Test
    void membersOfOtherCommunitiesAreNeverIncluded() {
        UUID home = community(6, true);
        UUID away = community(7, true);
        member(home, "Ana", "Pérez");
        member(away, "Luis", "Zapata");

        assertThat(names(communityApi.roster(home).orElseThrow())).containsExactly("Ana");
    }

    @Test
    void rosterMemberCarriesOnlyIdNamesAndSpouseId() {
        assertThat(Arrays.stream(RosterMember.class.getRecordComponents()).map(component -> component.getName()))
                .containsExactly("id", "givenName", "surnames", "spouseId");
        assertThat(Arrays.stream(CommunityRoster.class.getRecordComponents()).map(component -> component.getName()))
                .containsExactly("active", "members");
    }

    @Test
    void rosterRunsInAReadOnlyTransaction() throws NoSuchMethodException {
        Method method = CommunityApiService.class.getMethod("roster", UUID.class);

        assertThat(method.getAnnotation(Transactional.class)).isNotNull();
        assertThat(method.getAnnotation(Transactional.class).readOnly()).isTrue();
    }

    @Test
    void reciprocalSpousesOfTheSameCommunityCarryEachOthersId() {
        UUID home = community(8, true);
        UUID ana = member(home, "Ana", "Pérez");
        UUID luis = member(home, "Luis", "Pérez");
        member(home, "Eva", "Ruiz");
        marry(ana, luis);

        List<RosterMember> members = communityApi.roster(home).orElseThrow().members();

        assertThat(members).filteredOn(member -> member.id().equals(ana)).singleElement()
                .satisfies(member -> assertThat(member.spouseId()).contains(luis));
        assertThat(members).filteredOn(member -> member.id().equals(luis)).singleElement()
                .satisfies(member -> assertThat(member.spouseId()).contains(ana));
        assertThat(members).filteredOn(member -> member.givenName().equals("Eva")).singleElement()
                .satisfies(member -> assertThat(member.spouseId()).isEmpty());
    }

    @Test
    void aLinkThatIsNotReciprocalIsReadAsSingle() {
        UUID home = community(9, true);
        UUID ana = member(home, "Ana", "Pérez");
        UUID luis = member(home, "Luis", "Pérez");
        jdbc.update("update community_member set spouse_id = ? where id = ?", luis, ana);

        assertThat(communityApi.roster(home).orElseThrow().members()).allSatisfy(
                member -> assertThat(member.spouseId()).isEmpty());
    }

    @Test
    void aLinkCrossingCommunitiesIsReadAsSingleOnBothSides() {
        UUID home = community(10, true);
        UUID away = community(11, true);
        UUID ana = member(home, "Ana", "Pérez");
        UUID luis = member(away, "Luis", "Pérez");
        marry(ana, luis);

        assertThat(communityApi.roster(home).orElseThrow().members()).singleElement()
                .satisfies(member -> assertThat(member.spouseId()).isEmpty());
        assertThat(communityApi.roster(away).orElseThrow().members()).singleElement()
                .satisfies(member -> assertThat(member.spouseId()).isEmpty());
    }

    @Test
    void theCommunityOfAMemberIsReturned() {
        UUID home = community(12, true);
        UUID ana = member(home, "Ana", "Pérez");

        assertThat(communityApi.communityOfMember(ana)).contains(home);
    }

    @Test
    void theCommunityOfAnUnknownMemberIsEmpty() {
        assertThat(communityApi.communityOfMember(UUID.randomUUID())).isEmpty();
    }

    @Test
    void communityOfMemberRunsInAReadOnlyTransaction() throws NoSuchMethodException {
        Method method = CommunityApiService.class.getMethod("communityOfMember", UUID.class);

        assertThat(method.getAnnotation(Transactional.class)).isNotNull();
        assertThat(method.getAnnotation(Transactional.class).readOnly()).isTrue();
    }
}
