package io.github.escumartin.neocatecumenal.news.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.model.CreateNews;
import io.github.escumartin.neocatecumenal.generated.model.News;
import io.github.escumartin.neocatecumenal.generated.model.NewsAuthor;
import io.github.escumartin.neocatecumenal.generated.model.NewsAuthorKind;
import io.github.escumartin.neocatecumenal.generated.model.NewsPage;
import io.github.escumartin.neocatecumenal.generated.model.NewsSummary;
import io.github.escumartin.neocatecumenal.generated.model.UpdateNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorFilter;
import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorLabel;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsSummaryPage;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsSummaryView;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNewsCommand;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.NewsFieldInvalid;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

final class NewsMapper {

    private static final String COMMUNITY_FIELD = "authorCommunityId";

    private NewsMapper() {
    }

    static AuthorFilter toFilter(NewsAuthorKind kind, UUID communityId) {
        if (kind == null) {
            if (communityId != null) {
                throw new NewsFieldInvalid(COMMUNITY_FIELD, "FIELD_NOT_ALLOWED");
            }
            return new AuthorFilter.Any();
        }
        return switch (kind) {
            case PARISH -> {
                if (communityId != null) {
                    throw new NewsFieldInvalid(COMMUNITY_FIELD, "FIELD_NOT_ALLOWED");
                }
                yield new AuthorFilter.ParishOnly();
            }
            case COMMUNITY -> {
                if (communityId == null) {
                    throw new NewsFieldInvalid(COMMUNITY_FIELD, "COMMUNITY_REQUIRED");
                }
                yield new AuthorFilter.OfCommunity(new CommunityId(communityId));
            }
        };
    }

    static PublishNewsCommand toCommand(CreateNews request) {
        Optional<PublishNewsCommand.AuthorKind> kind = Optional.ofNullable(request.getAuthorKind())
                .map(requested -> switch (requested) {
                    case PARISH -> PublishNewsCommand.AuthorKind.PARISH;
                    case COMMUNITY -> PublishNewsCommand.AuthorKind.COMMUNITY;
                });
        Optional<CommunityId> community = Optional.ofNullable(request.getCommunityId()).map(CommunityId::new);
        return new PublishNewsCommand(kind, community, request.getTitle(), request.getBody());
    }

    static EditNewsCommand toCommand(UUID newsId, UpdateNews request) {
        return new EditNewsCommand(new NewsId(newsId), request.getVersion(), request.getTitle(), request.getBody());
    }

    static NewsPage toPageResponse(NewsSummaryPage page) {
        return new NewsPage(page.items().stream().map(NewsMapper::toSummary).toList(), page.page(), page.size(),
                Math.toIntExact(page.totalItems()));
    }

    static NewsSummary toSummary(NewsSummaryView view) {
        return new NewsSummary(view.id().value(), view.title(), view.excerpt(), utc(view.publishedAt()),
                toAuthor(view.authorLabel()), view.canManage())
                .editedAt(view.editedAt().map(NewsMapper::utc).orElse(null));
    }

    static News toResponse(NewsView view) {
        return new News(view.id().value(), view.title(), view.body(), utc(view.publishedAt()),
                toAuthor(view.authorLabel()), view.version(), view.canManage())
                .editedAt(view.editedAt().map(NewsMapper::utc).orElse(null));
    }

    private static NewsAuthor toAuthor(AuthorLabel label) {
        return switch (label) {
            case AuthorLabel.Parish parish -> new NewsAuthor(NewsAuthorKind.PARISH);
            case AuthorLabel.CommunityNumber community -> new NewsAuthor(NewsAuthorKind.COMMUNITY)
                    .communityId(community.community().value())
                    .communityNumber(community.number());
        };
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
