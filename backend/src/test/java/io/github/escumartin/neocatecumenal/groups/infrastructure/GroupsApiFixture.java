package io.github.escumartin.neocatecumenal.groups.infrastructure;

import io.github.escumartin.neocatecumenal.identity.TestUsers;
import io.github.escumartin.neocatecumenal.identity.application.port.out.IssuedSessionToken;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.AccessId;
import io.github.escumartin.neocatecumenal.identity.domain.CommunityId;
import io.github.escumartin.neocatecumenal.identity.domain.DisplayName;
import io.github.escumartin.neocatecumenal.identity.domain.PasswordHash;
import io.github.escumartin.neocatecumenal.identity.domain.PrivacyConsent;
import io.github.escumartin.neocatecumenal.identity.domain.Session;
import io.github.escumartin.neocatecumenal.identity.domain.User;
import io.github.escumartin.neocatecumenal.identity.domain.UserId;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;

final class GroupsApiFixture {

    private static final AtomicInteger ACCESS_IDS = new AtomicInteger(800000);

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final SessionRepository sessions;
    private final SessionTokenIssuer tokens;

    GroupsApiFixture(JdbcTemplate jdbc, UserRepository users, SessionRepository sessions,
            SessionTokenIssuer tokens) {
        this.jdbc = jdbc;
        this.users = users;
        this.sessions = sessions;
        this.tokens = tokens;
    }

    void reset() {
        jdbc.execute("truncate booking_status_change, booking, booking_request, room, event, "
                + "community_contact_consent, community_member, community, groups_used_draw_member, groups_used_draw, "
                + "identity_login_pair_throttle, "
                + "identity_login_ip_throttle, identity_session, identity_user, identity_community cascade");
    }

    UUID community(int number) {
        return community(number, true);
    }

    UUID deactivatedCommunity(int number) {
        return community(number, false);
    }

    private UUID community(int number, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into identity_community (id, number, active) values (?, ?, ?)", id, number, active);
        jdbc.update("insert into community (id, number, status, version) values (?, ?, ?, 0)", id, number,
                active ? "ACTIVE" : "DEACTIVATED");
        return id;
    }

    UUID member(UUID communityId, String givenName, String surnames) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into community_member (id, community_id, given_name, surnames, mobile, email, version) "
                + "values (?, ?, ?, ?, '600000001', 'contact@example.test', 0)", id, communityId, givenName,
                surnames);
        return id;
    }

    UUID usedDraw(UUID communityId, Instant markedAt, int groupCount, Map<UUID, Integer> groupOf) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into groups_used_draw (id, community_id, group_count, marked_at) values (?, ?, ?, ?)", id,
                communityId, groupCount, java.sql.Timestamp.from(markedAt));
        groupOf.forEach((member, group) -> jdbc.update(
                "insert into groups_used_draw_member (used_draw_id, member_id, group_number) values (?, ?, ?)", id,
                member, group));
        return id;
    }

    void marry(UUID first, UUID second) {
        jdbc.update("update community_member set spouse_id = ? where id = ?", second, first);
        jdbc.update("update community_member set spouse_id = ? where id = ?", first, second);
    }

    String bearer(UserRole role, UUID communityId) {
        return bearerOf(user(role, communityId, false, true));
    }

    String bearerWithNoticePending(UserRole role, UUID communityId) {
        return bearerOf(user(role, communityId, false, false));
    }

    String bearerWithPasswordChangePending(UserRole role, UUID communityId) {
        return bearerOf(user(role, communityId, true, true));
    }

    String bearerOfDeletedUser(UserRole role, UUID communityId) {
        UUID userId = user(role, communityId, false, true);
        String bearer = bearerOf(userId);
        jdbc.update("delete from identity_user where id = ?", userId);
        return bearer;
    }

    private UUID user(UserRole role, UUID communityId, boolean passwordChangeRequired, boolean noticeAccepted) {
        User user = users.save(TestUsers.newUser(new UserId(UUID.randomUUID()),
                new AccessId(ACCESS_IDS.incrementAndGet()), new DisplayName("Test Person"), role,
                new CommunityId(communityId), new PasswordHash("{argon2}hash"), passwordChangeRequired,
                noticeAccepted ? new PrivacyConsent("v1", Instant.now()) : null));
        return user.id().value();
    }

    private String bearerOf(UUID userId) {
        IssuedSessionToken issued = tokens.issue();
        sessions.save(Session.open(new UserId(userId), issued.hash(), Instant.now()));
        return "Bearer " + issued.token();
    }
}
