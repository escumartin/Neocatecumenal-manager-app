package io.github.escumartin.neocatecumenal.agenda.domain;

public final class EventPolicy {

    private EventPolicy() {
    }

    public static CommunityId actingCommunity(Actor actor, CommunityId requested) {
        return switch (actor.role()) {
            case REGISTERED -> throw new AgendaForbidden();
            case MODERATOR -> moderatorCommunity(actor, requested);
            case ADMINISTRATOR -> administratorCommunity(requested);
        };
    }

    public static void requireAccessTo(Actor actor, CommunityId owner) {
        switch (actor.role()) {
            case REGISTERED -> throw new AgendaForbidden();
            case MODERATOR -> moderatorCommunity(actor, owner);
            case ADMINISTRATOR -> {
            }
        }
    }

    public static void requireCanCreate(Actor actor, CommunityId actingCommunity) {
        switch (actor.role()) {
            case REGISTERED -> throw new AgendaForbidden();
            case MODERATOR -> moderatorCommunity(actor, actingCommunity);
            case ADMINISTRATOR -> {
            }
        }
    }

    public static CommunityId listingCommunity(Actor actor, CommunityId requested) {
        return switch (actor.role()) {
            case REGISTERED, MODERATOR -> ownCommunityOnly(actor, requested);
            case ADMINISTRATOR -> administratorCommunity(requested);
        };
    }

    public static boolean canSee(Actor actor, Event event) {
        return actor.role() == ActorRole.ADMINISTRATOR || involves(actor.ownCommunityId(), event);
    }

    public static boolean canManage(Actor actor, Event event) {
        return switch (actor.role()) {
            case REGISTERED -> false;
            case MODERATOR -> involves(actor.ownCommunityId(), event);
            case ADMINISTRATOR -> true;
        };
    }

    public static void requireCanView(Actor actor, Event event) {
        if (!canSee(actor, event)) {
            throw new EventNotFound();
        }
    }

    public static void requireCanManage(Actor actor, Event event) {
        requireCanView(actor, event);
        if (!canManage(actor, event)) {
            throw new AgendaForbidden();
        }
    }

    private static boolean involves(CommunityId community, Event event) {
        return event.communityId().equals(community)
                || event.content() instanceof EucharistContent eucharist && eucharist.participants().contains(community);
    }

    private static CommunityId ownCommunityOnly(Actor actor, CommunityId requested) {
        if (requested == null || requested.equals(actor.ownCommunityId())) {
            return actor.ownCommunityId();
        }
        throw new AgendaForbidden();
    }

    public static void requireStaff(Actor actor) {
        if (actor.role() == ActorRole.REGISTERED) {
            throw new AgendaForbidden();
        }
    }

    public static boolean canSee(Actor actor, CommunityId owner) {
        return switch (actor.role()) {
            case REGISTERED -> false;
            case MODERATOR -> owner.equals(actor.ownCommunityId());
            case ADMINISTRATOR -> true;
        };
    }

    private static CommunityId moderatorCommunity(Actor actor, CommunityId requested) {
        if (requested == null || requested.equals(actor.ownCommunityId())) {
            return actor.ownCommunityId();
        }
        throw new AgendaForbidden();
    }

    private static CommunityId administratorCommunity(CommunityId requested) {
        if (requested == null) {
            throw new AgendaFieldInvalid("communityId", "COMMUNITY_REQUIRED");
        }
        return requested;
    }
}
