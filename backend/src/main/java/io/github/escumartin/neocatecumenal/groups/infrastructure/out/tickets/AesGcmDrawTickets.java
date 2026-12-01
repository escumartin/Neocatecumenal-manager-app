package io.github.escumartin.neocatecumenal.groups.infrastructure.out.tickets;

import io.github.escumartin.neocatecumenal.groups.application.port.out.DrawTickets;
import io.github.escumartin.neocatecumenal.groups.domain.GroupsDomainException;
import io.github.escumartin.neocatecumenal.groups.domain.MemberRef;
import io.github.escumartin.neocatecumenal.groups.domain.PendingDraw;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public class AesGcmDrawTickets implements DrawTickets {

    static final Duration TIME_TO_LIVE = Duration.ofHours(12);
    static final int MAX_TOKEN_LENGTH = 8192;

    private static final byte VERSION = 1;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BITS = 256;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int HEADER_BYTES = 1 + 16 + 16 + 8 + 4 + 1 + 2;
    private static final int ENTRY_BYTES = 16 + 1;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Instant> revoked = new ConcurrentHashMap<>();

    public AesGcmDrawTickets() {
        try {
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(KEY_BITS, random);
            this.key = generator.generateKey();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("No se pudo generar la clave de las fichas", exception);
        }
    }

    @Override
    public String issue(UUID userId, PendingDraw draw) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData(userId));
            byte[] sealed = cipher.doFinal(serialize(draw));
            byte[] token = ByteBuffer.allocate(nonce.length + sealed.length).put(nonce).put(sealed).array();
            return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("No se pudo emitir la ficha del reparto", exception);
        }
    }

    @Override
    public Optional<PendingDraw> redeem(UUID userId, String token, Instant now) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        try {
            byte[] raw = Base64.getUrlDecoder().decode(token);
            if (raw.length <= NONCE_BYTES) {
                return Optional.empty();
            }
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, raw, 0, NONCE_BYTES));
            cipher.updateAAD(associatedData(userId));
            PendingDraw draw = deserialize(cipher.doFinal(raw, NONCE_BYTES, raw.length - NONCE_BYTES));
            return now.isAfter(draw.issuedAt().plus(TIME_TO_LIVE)) || isRevoked(draw.drawId(), now)
                    ? Optional.empty() : Optional.of(draw);
        } catch (GeneralSecurityException | IllegalArgumentException | BufferUnderflowException | DateTimeException
                | GroupsDomainException exception) {
            return Optional.empty();
        }
    }

    @Override
    public void revoke(UUID drawId, Instant now) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    registerRevocation(drawId, now);
                }
            });
            return;
        }
        registerRevocation(drawId, now);
    }

    private void registerRevocation(UUID drawId, Instant now) {
        revoked.values().removeIf(expiry -> expiry.isBefore(now));
        revoked.put(drawId, now.plus(TIME_TO_LIVE));
    }

    int revocations() {
        return revoked.size();
    }

    private boolean isRevoked(UUID drawId, Instant now) {
        Instant expiry = revoked.get(drawId);
        return expiry != null && !now.isAfter(expiry);
    }

    private static byte[] associatedData(UUID userId) {
        ByteBuffer buffer = ByteBuffer.allocate(1 + 16).put(VERSION);
        putUuid(buffer, userId);
        return buffer.array();
    }

    private static byte[] serialize(PendingDraw draw) {
        ByteBuffer buffer = ByteBuffer.allocate(HEADER_BYTES + ENTRY_BYTES * draw.groupOf().size());
        buffer.put(VERSION);
        putUuid(buffer, draw.drawId());
        putUuid(buffer, draw.communityId());
        buffer.putLong(draw.issuedAt().getEpochSecond()).putInt(draw.issuedAt().getNano());
        buffer.put((byte) draw.groupCount()).putShort((short) draw.groupOf().size());
        draw.groupOf().forEach((member, group) -> {
            putUuid(buffer, member.value());
            buffer.put(group.byteValue());
        });
        return buffer.array();
    }

    private static PendingDraw deserialize(byte[] plain) {
        ByteBuffer buffer = ByteBuffer.wrap(plain);
        if (buffer.get() != VERSION) {
            throw new IllegalArgumentException("Versión de ficha desconocida");
        }
        UUID drawId = getUuid(buffer);
        UUID communityId = getUuid(buffer);
        Instant issuedAt = Instant.ofEpochSecond(buffer.getLong(), buffer.getInt());
        int groupCount = buffer.get();
        int size = buffer.getShort();
        Map<MemberRef, Integer> groupOf = new HashMap<>();
        for (int index = 0; index < size; index++) {
            groupOf.put(new MemberRef(getUuid(buffer)), (int) buffer.get());
        }
        return new PendingDraw(drawId, communityId, issuedAt, groupCount, groupOf);
    }

    private static void putUuid(ByteBuffer buffer, UUID id) {
        buffer.putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits());
    }

    private static UUID getUuid(ByteBuffer buffer) {
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}
