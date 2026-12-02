package io.github.escumartin.neocatecumenal.agenda.domain;

import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class EucharistContent implements EventContent {

    private static final String PARTICIPANTS = "participantCommunityIds";
    private static final String HOLDER = "bookingCommunityId";

    private final Set<CommunityId> participants;
    private final CommunityId holder;

    public EucharistContent(Set<CommunityId> participants, CommunityId holder) {
        this(new Snapshot(participants, holder));
        if (participants.isEmpty()) {
            throw new AgendaFieldInvalid(PARTICIPANTS, "PARTICIPANTS_REQUIRED");
        }
        if (!participants.contains(holder)) {
            throw new AgendaFieldInvalid(HOLDER, "HOLDER_NOT_PARTICIPANT");
        }
    }

    private EucharistContent(Snapshot snapshot) {
        this.participants = Set.copyOf(snapshot.participants());
        this.holder = Objects.requireNonNull(snapshot.holder());
    }

    public static EucharistContent restore(Set<CommunityId> participants, CommunityId holder) {
        return new EucharistContent(new Snapshot(participants, holder));
    }

    public static EucharistContent forCreation(Actor actor, CommunityId actingCommunity,
            Set<CommunityId> participants, CommunityId chosenHolder, boolean withPlace,
            Map<CommunityId, Integer> numbersById) {
        if (participants.isEmpty()) {
            throw new AgendaFieldInvalid(PARTICIPANTS, "PARTICIPANTS_REQUIRED");
        }
        if (actor.role() == ActorRole.MODERATOR && !participants.contains(actingCommunity)) {
            throw new AgendaFieldInvalid(PARTICIPANTS, "OWN_COMMUNITY_REQUIRED");
        }
        CommunityId holder;
        if (!withPlace) {
            holder = nextHolder(participants, numbersById);
        } else if (actor.role() == ActorRole.MODERATOR) {
            holder = actingCommunity;
        } else {
            holder = chosenHolder != null ? chosenHolder : actingCommunity;
        }
        return new EucharistContent(participants, holder);
    }

    public EucharistContent withParticipants(Actor actor, Set<CommunityId> newParticipants,
            Map<CommunityId, Integer> numbersById) {
        if (newParticipants.isEmpty()) {
            throw new AgendaFieldInvalid(PARTICIPANTS, "PARTICIPANTS_REQUIRED");
        }
        if (actor.role() == ActorRole.MODERATOR && !newParticipants.contains(actor.ownCommunityId())) {
            throw new AgendaFieldInvalid(PARTICIPANTS, "OWN_COMMUNITY_REQUIRED");
        }
        CommunityId newHolder = newParticipants.contains(holder) ? holder : nextHolder(newParticipants, numbersById);
        return new EucharistContent(newParticipants, newHolder);
    }

    public static CommunityId nextHolder(Set<CommunityId> among, Map<CommunityId, Integer> numbersById) {
        return among.stream()
                .min(Comparator.comparingInt((CommunityId community) -> numbersById
                        .getOrDefault(community, Integer.MAX_VALUE))
                        .thenComparing(community -> community.value().toString()))
                .orElseThrow(() -> new AgendaFieldInvalid(PARTICIPANTS, "PARTICIPANTS_REQUIRED"));
    }

    private record Snapshot(Set<CommunityId> participants, CommunityId holder) {
    }

    public Set<CommunityId> participants() {
        return participants;
    }

    public CommunityId holder() {
        return holder;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof EucharistContent that && participants.equals(that.participants)
                && holder.equals(that.holder);
    }

    @Override
    public int hashCode() {
        return Objects.hash(participants, holder);
    }
}
