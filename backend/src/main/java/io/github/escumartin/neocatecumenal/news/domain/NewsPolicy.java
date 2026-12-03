package io.github.escumartin.neocatecumenal.news.domain;

import java.util.Optional;

public final class NewsPolicy {

    private NewsPolicy() {
    }

    public static void requireCanCreate(Actor actor, NewsAuthor author) {
        boolean allowed = switch (actor.role()) {
            case ADMINISTRATOR -> true;
            case MODERATOR -> isCommunityAuthor(author, actor.community());
            case REGISTERED -> false;
        };
        if (!allowed) {
            throw new NewsForbidden();
        }
    }

    public static boolean canManage(Optional<Actor> actor, News news) {
        return actor.filter(current -> switch (current.role()) {
            case ADMINISTRATOR -> true;
            case MODERATOR -> isCommunityAuthor(news.author(), current.community());
            case REGISTERED -> false;
        }).isPresent();
    }

    public static void requireCanManage(Actor actor, News news) {
        if (!canManage(Optional.of(actor), news)) {
            throw new NewsForbidden();
        }
    }

    private static boolean isCommunityAuthor(NewsAuthor author, CommunityId community) {
        return author instanceof NewsAuthor.CommunityAuthor communityAuthor
                && communityAuthor.community().equals(community);
    }
}
