package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNewsCommand.AuthorKind;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityInfo;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsFieldInvalid;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsPolicy;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class PublishNewsService implements PublishNews {

    private static final Logger log = LoggerFactory.getLogger(PublishNewsService.class);
    private static final String COMMUNITY_FIELD = "communityId";

    private final NewsRepository news;
    private final CommunityDirectory communities;
    private final Clock clock;

    public PublishNewsService(NewsRepository news, CommunityDirectory communities, Clock clock) {
        this.news = news;
        this.communities = communities;
        this.clock = clock;
    }

    @Override
    @Transactional
    public NewsView publish(Actor actor, PublishNewsCommand command) {
        NewsAuthor author = resolveAuthor(actor, command);
        NewsTitle title = new NewsTitle(command.title());
        NewsBody body = new NewsBody(command.body());
        if (author instanceof NewsAuthor.CommunityAuthor community) {
            requireOpenCommunity(community.community());
        }
        News saved = news.save(News.publish(new NewsId(UUID.randomUUID()), author, title, body, clock.instant()));
        AuthorCommunityIds.describe(log.atInfo().addKeyValue("newsId", saved.id().value()), saved.author())
                .log("Noticia publicada");
        return NewsViews.view(saved, Optional.of(actor), communities.numbers());
    }

    private static NewsAuthor resolveAuthor(Actor actor, PublishNewsCommand command) {
        if (command.authorKind().orElse(AuthorKind.COMMUNITY) == AuthorKind.PARISH) {
            NewsAuthor parish = new NewsAuthor.Parish();
            NewsPolicy.requireCanCreate(actor, parish);
            if (command.community().isPresent()) {
                throw new NewsFieldInvalid(COMMUNITY_FIELD, "FIELD_NOT_ALLOWED");
            }
            return parish;
        }
        Optional<CommunityId> target = command.community().or(() -> ownCommunity(actor));
        if (target.isEmpty()) {
            throw new NewsFieldInvalid(COMMUNITY_FIELD, "COMMUNITY_REQUIRED");
        }
        NewsAuthor author = new NewsAuthor.CommunityAuthor(target.get());
        NewsPolicy.requireCanCreate(actor, author);
        return author;
    }

    private static Optional<CommunityId> ownCommunity(Actor actor) {
        return actor.role() == ActorRole.ADMINISTRATOR ? Optional.empty() : Optional.of(actor.community());
    }

    private void requireOpenCommunity(CommunityId community) {
        if (!communities.lockForShare(community)) {
            throw new NewsFieldInvalid(COMMUNITY_FIELD, "COMMUNITY_NOT_FOUND");
        }
        CommunityInfo info = communities.find(community)
                .orElseThrow(() -> new NewsFieldInvalid(COMMUNITY_FIELD, "COMMUNITY_NOT_FOUND"));
        if (!info.active()) {
            throw new NewsFieldInvalid(COMMUNITY_FIELD, "COMMUNITY_DEACTIVATED");
        }
    }
}
