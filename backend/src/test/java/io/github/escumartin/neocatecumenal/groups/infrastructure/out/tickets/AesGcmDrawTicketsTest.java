package io.github.escumartin.neocatecumenal.groups.infrastructure.out.tickets;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class AesGcmDrawTicketsTest {

    private static final Instant ISSUED = Instant.parse("2026-11-30T10:00:00Z");

    private static final UUID USER = UUID.randomUUID();

    private final AesGcmDrawTickets tickets = new AesGcmDrawTickets();

    private static PendingDraw pending(int members) {
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        for (int index = 0; index < members; index++) {
            groupOf.put(new MemberRef(UUID.randomUUID()), 1 + index % 20);
        }
        return new PendingDraw(UUID.randomUUID(), UUID.randomUUID(), ISSUED, 20, groupOf);
    }

    private static boolean containsSequence(byte[] haystack, byte[] needle) {
        for (int start = 0; start + needle.length <= haystack.length; start++) {
            if (Arrays.equals(haystack, start, start + needle.length, needle, 0, needle.length)) {
                return true;
            }
        }
        return false;
    }

    private static byte[] bytesOf(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits())
                .array();
    }

    @Test
    void aTokenReturnsTheSameDrawWhileItIsValid() {
        PendingDraw pending = pending(9);

        String token = tickets.issue(USER, pending);

        assertThat(tickets.redeem(USER, token, ISSUED.plusSeconds(60))).contains(pending);
    }

    @Test
    void theTokenIsUrlSafeBase64() {
        String token = tickets.issue(USER, pending(9));

        assertThat(token).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void issuingTheSameDrawTwiceGivesDifferentTokens() {
        PendingDraw pending = pending(9);

        assertThat(tickets.issue(USER, pending)).isNotEqualTo(tickets.issue(USER, pending));
    }

    @Test
    void aTamperedTokenIsRejected() {
        byte[] raw = Base64.getUrlDecoder().decode(tickets.issue(USER, pending(9)));
        raw[raw.length / 2] ^= 1;

        assertThat(tickets.redeem(USER, Base64.getUrlEncoder().withoutPadding().encodeToString(raw), ISSUED.plusSeconds(1)))
                .isEmpty();
    }

    @Test
    void aTruncatedTokenIsRejected() {
        String token = tickets.issue(USER, pending(9));

        assertThat(tickets.redeem(USER, token.substring(0, token.length() - 4), ISSUED.plusSeconds(1))).isEmpty();
    }

    @Test
    void aTokenIsValidUntilTwelveHoursAfterItWasIssued() {
        String token = tickets.issue(USER, pending(9));

        assertThat(tickets.redeem(USER, token, ISSUED.plus(Duration.ofHours(12)).minusSeconds(1))).isPresent();
        assertThat(tickets.redeem(USER, token, ISSUED.plus(Duration.ofHours(12)).plusSeconds(1))).isEmpty();
    }

    @Test
    void aTokenIssuedWithAnotherKeyIsRejected() {
        String token = new AesGcmDrawTickets().issue(USER, pending(9));

        assertThat(tickets.redeem(USER, token, ISSUED.plusSeconds(1))).isEmpty();
    }

    @Test
    void aTokenLongerThanEightKilobytesIsRejected() {
        assertThat(tickets.redeem(USER, "A".repeat(8193), ISSUED)).isEmpty();
    }

    @Test
    void anEmptyBlankOrMalformedTokenIsRejected() {
        assertThat(tickets.redeem(USER, "", ISSUED)).isEmpty();
        assertThat(tickets.redeem(USER, "   ", ISSUED)).isEmpty();
        assertThat(tickets.redeem(USER, "!!not-base64!!", ISSUED)).isEmpty();
        assertThat(tickets.redeem(USER, null, ISSUED)).isEmpty();
    }

    @Test
    void theDrawCannotBeReadFromTheToken() {
        PendingDraw pending = pending(9);

        byte[] raw = Base64.getUrlDecoder().decode(tickets.issue(USER, pending));

        pending.groupOf().keySet().forEach(member -> assertThat(containsSequence(raw, bytesOf(member.value())))
                .isFalse());
        assertThat(containsSequence(raw, bytesOf(pending.drawId()))).isFalse();
        assertThat(containsSequence(raw, bytesOf(pending.communityId()))).isFalse();
    }

    @Test
    void theTokenOfEightyMembersFitsInEightKilobytesAndRoundTrips() {
        PendingDraw pending = pending(80);

        String token = tickets.issue(USER, pending);

        assertThat(token.length()).isLessThanOrEqualTo(8192);
        Optional<PendingDraw> redeemed = tickets.redeem(USER, token, ISSUED.plusSeconds(5));
        assertThat(redeemed).contains(pending);
    }

    @Test
    void aTokenCannotBeRedeemedByAnotherUser() {
        String token = tickets.issue(USER, pending(9));

        assertThat(tickets.redeem(UUID.randomUUID(), token, ISSUED.plusSeconds(60))).isEmpty();
        assertThat(tickets.redeem(USER, token, ISSUED.plusSeconds(60))).isPresent();
    }

    @Test
    void aRevokedDrawCannotBeRedeemedAgainWhileItsTokenCouldStillBeValid() {
        PendingDraw pending = pending(9);
        String token = tickets.issue(USER, pending);
        tickets.revoke(pending.drawId(), ISSUED.plusSeconds(30));

        assertThat(tickets.redeem(USER, token, ISSUED.plusSeconds(60))).isEmpty();
        assertThat(tickets.redeem(USER, token, ISSUED.plus(Duration.ofHours(11)))).isEmpty();
    }

    @Test
    void revokingOneDrawLeavesTheOthersRedeemable() {
        PendingDraw revoked = pending(9);
        PendingDraw untouched = pending(9);
        String untouchedToken = tickets.issue(USER, untouched);
        tickets.issue(USER, revoked);

        tickets.revoke(revoked.drawId(), ISSUED.plusSeconds(30));

        assertThat(tickets.redeem(USER, untouchedToken, ISSUED.plusSeconds(60))).contains(untouched);
    }

    @Test
    void aRevocationIsForgottenOnceEveryTokenThatCouldCarryItHasExpired() {
        PendingDraw pending = pending(9);
        tickets.revoke(pending.drawId(), ISSUED.plusSeconds(30));
        tickets.revoke(UUID.randomUUID(), ISSUED.plus(Duration.ofHours(13)));

        assertThat(tickets.revocations()).isEqualTo(1);
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void aRevocationInsideATransactionTakesEffectOnlyAfterTheCommit() {
        PendingDraw pending = pending(9);
        String token = tickets.issue(USER, pending);
        TransactionSynchronizationManager.initSynchronization();

        tickets.revoke(pending.drawId(), ISSUED.plusSeconds(30));

        assertThat(tickets.redeem(USER, token, ISSUED.plusSeconds(60))).contains(pending);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(tickets.redeem(USER, token, ISSUED.plusSeconds(60))).isEmpty();
    }

    @Test
    void aRevocationInsideATransactionThatRollsBackIsNeverApplied() {
        PendingDraw pending = pending(9);
        String token = tickets.issue(USER, pending);
        TransactionSynchronizationManager.initSynchronization();

        tickets.revoke(pending.drawId(), ISSUED.plusSeconds(30));
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        assertThat(tickets.redeem(USER, token, ISSUED.plusSeconds(60))).contains(pending);
    }
}
