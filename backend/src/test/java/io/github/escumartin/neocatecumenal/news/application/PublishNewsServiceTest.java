package io.github.escumartin.neocatecumenal.news.application;

import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.CLOCK;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.DEACTIVATED;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.MODERATOR_ONE;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.NOW;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.ONE;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.REGISTERED_ONE;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.TWO;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorLabel;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNewsCommand.AuthorKind;
import io.github.escumartin.neocatecumenal.news.application.service.PublishNewsService;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.NewsFieldInvalid;
import io.github.escumartin.neocatecumenal.news.domain.NewsForbidden;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PublishNewsServiceTest {

    private List<String> trace;
    private InMemoryNewsRepository news;
    private PublishNewsService service;

    @BeforeEach
    void setUp() {
        trace = new ArrayList<>();
        news = new InMemoryNewsRepository(trace);
        service = new PublishNewsService(news, NewsApplicationFixtures.directory(trace), CLOCK);
    }

    private static PublishNewsCommand command(Optional<AuthorKind> kind, Optional<CommunityId> community,
            String title, String body) {
        return new PublishNewsCommand(kind, community, title, body);
    }

    private static PublishNewsCommand ownCommunity() {
        return command(Optional.empty(), Optional.empty(), "Notice", "Body");
    }

    @Test
    void aModeratorPublishesInTheirOwnCommunityByDefault() {
        NewsView view = service.publish(MODERATOR_ONE, ownCommunity());

        assertThat(view.authorLabel()).isEqualTo(new AuthorLabel.CommunityNumber(ONE, 1));
        assertThat(view.title()).isEqualTo("Notice");
        assertThat(view.body()).isEqualTo("Body");
        assertThat(view.publishedAt()).isEqualTo(NOW);
        assertThat(view.editedAt()).isEmpty();
        assertThat(view.version()).isZero();
        assertThat(view.canManage()).isTrue();
        assertThat(news.all()).extracting(stored -> stored.id()).containsExactly(view.id());
    }

    @Test
    void aModeratorMayNameTheirOwnCommunityExplicitly() {
        NewsView view = service.publish(MODERATOR_ONE,
                command(Optional.of(AuthorKind.COMMUNITY), Optional.of(ONE), "Notice", "Body"));

        assertThat(view.authorLabel()).isEqualTo(new AuthorLabel.CommunityNumber(ONE, 1));
    }

    @Test
    void aModeratorNamingAnotherCommunityIsForbidden() {
        assertThatThrownBy(() -> service.publish(MODERATOR_ONE,
                command(Optional.of(AuthorKind.COMMUNITY), Optional.of(TWO), "Notice", "Body")))
                .isInstanceOf(NewsForbidden.class);

        assertThat(news.all()).isEmpty();
    }

    @Test
    void aModeratorPublishingAsParishIsForbiddenBeforeTheTextIsValidated() {
        assertThatThrownBy(() -> service.publish(MODERATOR_ONE,
                command(Optional.of(AuthorKind.PARISH), Optional.empty(), "  ", "Body")))
                .isInstanceOf(NewsForbidden.class);

        assertThat(news.all()).isEmpty();
    }

    @Test
    void aModeratorSendingAnotherCommunityIsForbiddenBeforeTheTextIsValidated() {
        assertThatThrownBy(() -> service.publish(MODERATOR_ONE,
                command(Optional.empty(), Optional.of(TWO), "", "")))
                .isInstanceOf(NewsForbidden.class);
    }

    @Test
    void aRegisteredUserIsForbidden() {
        assertThatThrownBy(() -> service.publish(REGISTERED_ONE, ownCommunity()))
                .isInstanceOf(NewsForbidden.class);

        assertThat(news.all()).isEmpty();
    }

    @Test
    void locksTheCommunityForShareBeforeInserting() {
        service.publish(MODERATOR_ONE, ownCommunity());

        assertThat(trace).containsExactly("lock:" + ONE.value(), "save");
    }

    @Test
    void aCommunityThatNoLongerExistsIsRejectedWithoutInserting() {
        Actor orphanModerator = new Actor(ActorRole.MODERATOR,
                UNKNOWN);

        assertThatThrownBy(() -> service.publish(orphanModerator, ownCommunity()))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("COMMUNITY_NOT_FOUND");
                });

        assertThat(news.all()).isEmpty();
    }

    @Test
    void aDeactivatedCommunityIsRejectedWithoutInserting() {
        Actor deactivatedModerator = new Actor(ActorRole.MODERATOR,
                DEACTIVATED);

        assertThatThrownBy(() -> service.publish(deactivatedModerator, ownCommunity()))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("COMMUNITY_DEACTIVATED");
                });

        assertThat(news.all()).isEmpty();
    }

    @Test
    void anInvalidTitleIsReportedByFieldWithoutInserting() {
        assertThatThrownBy(() -> service.publish(MODERATOR_ONE,
                command(Optional.empty(), Optional.empty(), "   ", "Body")))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("title");
                    assertThat(failure.code()).isEqualTo("REQUIRED");
                });

        assertThat(news.all()).isEmpty();
    }

    @Test
    void anInvalidBodyIsReportedByFieldWithoutInserting() {
        assertThatThrownBy(() -> service.publish(MODERATOR_ONE,
                command(Optional.empty(), Optional.empty(), "Notice", "x".repeat(4001))))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("body");
                    assertThat(failure.code()).isEqualTo("TOO_LONG");
                });

        assertThat(news.all()).isEmpty();
    }

    @Test
    void logsOnlyTheIdentifiersAndNeverTheText() {
        try (LogCapture logs = new LogCapture(PublishNewsService.class)) {
            NewsView view = service.publish(MODERATOR_ONE,
                    command(Optional.empty(), Optional.empty(), "Secret title", "Secret body"));

            assertThat(logs.events()).hasSize(1);
            var event = logs.events().getFirst();
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                    .containsExactlyInAnyOrder(tuple("newsId", view.id().value()),
                            tuple("authorKind", "COMMUNITY"), tuple("authorCommunityId", ONE.value()));
            assertThat(event.getFormattedMessage()).doesNotContain("Secret");
        }
    }
}
