package io.github.escumartin.neocatecumenal.news.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorLabel;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.service.GetNewsService;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GetNewsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final CommunityId ONE = new CommunityId(UUID.randomUUID());
    private static final CommunityId TWO = new CommunityId(UUID.randomUUID());

    private InMemoryNewsRepository news;
    private GetNewsService service;

    @BeforeEach
    void setUp() {
        news = new InMemoryNewsRepository();
        FakeCommunityDirectory directory = new FakeCommunityDirectory();
        directory.add(ONE, 1);
        directory.add(TWO, 7);
        service = new GetNewsService(news, directory, Clock.fixed(NOW, ZoneId.of("UTC")));
    }

    private News publish(NewsAuthor author, Instant at) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle("Title"),
                new NewsBody("Full body\nwith lines"), at));
    }

    @Test
    void returnsTheFullBodyAndTheVersionToAnAnonymousVisitor() {
        News published = publish(new NewsAuthor.CommunityAuthor(TWO), NOW.minusSeconds(60));

        NewsView view = service.get(Optional.empty(), published.id());

        assertThat(view.id()).isEqualTo(published.id());
        assertThat(view.title()).isEqualTo("Title");
        assertThat(view.body()).isEqualTo("Full body\nwith lines");
        assertThat(view.publishedAt()).isEqualTo(NOW.minusSeconds(60));
        assertThat(view.editedAt()).isEmpty();
        assertThat(view.version()).isZero();
        assertThat(view.authorLabel()).isEqualTo(new AuthorLabel.CommunityNumber(TWO, 7));
        assertThat(view.canManage()).isFalse();
    }

    @Test
    void labelsParishNews() {
        News published = publish(new NewsAuthor.Parish(), NOW.minusSeconds(60));

        assertThat(service.get(Optional.empty(), published.id()).authorLabel()).isEqualTo(new AuthorLabel.Parish());
    }

    @Test
    void reportsTheEditionInstantAndVersion() {
        News published = publish(new NewsAuthor.Parish(), NOW.minusSeconds(60));
        published.edit(0, new NewsTitle("New title"), new NewsBody("New body"), NOW.minusSeconds(30));

        NewsView view = service.get(Optional.empty(), published.id());

        assertThat(view.editedAt()).contains(NOW.minusSeconds(30));
        assertThat(view.version()).isEqualTo(1);
    }

    @Test
    void aModeratorOfTheAuthorCommunityCanManage() {
        News published = publish(new NewsAuthor.CommunityAuthor(ONE), NOW.minusSeconds(60));

        assertThat(service.get(Optional.of(new Actor(ActorRole.MODERATOR, ONE)), published.id()).canManage())
                .isTrue();
        assertThat(service.get(Optional.of(new Actor(ActorRole.MODERATOR, TWO)), published.id()).canManage())
                .isFalse();
    }

    @Test
    void anAdministratorCanManageAnyNews() {
        News published = publish(new NewsAuthor.Parish(), NOW.minusSeconds(60));

        assertThat(service.get(Optional.of(new Actor(ActorRole.ADMINISTRATOR, ONE)), published.id()).canManage())
                .isTrue();
    }

    @Test
    void aRegisteredUserCannotManage() {
        News published = publish(new NewsAuthor.CommunityAuthor(ONE), NOW.minusSeconds(60));

        assertThat(service.get(Optional.of(new Actor(ActorRole.REGISTERED, ONE)), published.id()).canManage())
                .isFalse();
    }

    @Test
    void failsForAnUnknownNews() {
        assertThatThrownBy(() -> service.get(Optional.empty(), new NewsId(UUID.randomUUID())))
                .isInstanceOf(NewsNotFound.class);
    }

    @Test
    void failsForNewsPublishedMoreThanOneYearAgo() {
        News expired = publish(new NewsAuthor.Parish(), NOW.minusSeconds(366L * 24 * 3600));

        assertThatThrownBy(() -> service.get(Optional.empty(), expired.id())).isInstanceOf(NewsNotFound.class);
    }
}
