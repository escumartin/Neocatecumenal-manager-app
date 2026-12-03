package io.github.escumartin.neocatecumenal.news.application;

import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.ADMINISTRATOR;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.CLOCK;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.MODERATOR_ONE;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.MODERATOR_TWO;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.NOW;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.ONE;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.REGISTERED_ONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.escumartin.neocatecumenal.news.application.service.DeleteNewsService;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsForbidden;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DeleteNewsServiceTest {

    private InMemoryNewsRepository news;
    private DeleteNewsService service;

    @BeforeEach
    void setUp() {
        news = new InMemoryNewsRepository();
        service = new DeleteNewsService(news, CLOCK);
    }

    private News stored(NewsAuthor author, Instant at) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle("Secret title"),
                new NewsBody("Secret body"), at));
    }

    private News ownNews() {
        return stored(new NewsAuthor.CommunityAuthor(ONE), NOW.minusSeconds(60));
    }

    @Test
    void aModeratorDeletesTheNewsOfTheirCommunityForGood() {
        News target = ownNews();

        service.delete(MODERATOR_ONE, target.id());

        assertThat(news.all()).isEmpty();
    }

    @Test
    void anUnknownNewsItemIsNotFound() {
        assertThatThrownBy(() -> service.delete(MODERATOR_ONE, new NewsId(UUID.randomUUID())))
                .isInstanceOf(NewsNotFound.class);
    }

    @Test
    void anExpiredNewsItemIsNotFound() {
        News expired = stored(new NewsAuthor.CommunityAuthor(ONE), NOW.minusSeconds(400L * 24 * 3600));

        assertThatThrownBy(() -> service.delete(MODERATOR_ONE, expired.id())).isInstanceOf(NewsNotFound.class);
    }

    @Test
    void notFoundComesBeforeForbidden() {
        assertThatThrownBy(() -> service.delete(REGISTERED_ONE, new NewsId(UUID.randomUUID())))
                .isInstanceOf(NewsNotFound.class);
    }

    @Test
    void aModeratorCannotDeleteParishNews() {
        News parish = stored(new NewsAuthor.Parish(), NOW.minusSeconds(60));

        assertThatThrownBy(() -> service.delete(MODERATOR_ONE, parish.id())).isInstanceOf(NewsForbidden.class);

        assertThat(news.all()).hasSize(1);
    }

    @Test
    void aModeratorCannotDeleteTheNewsOfAnotherCommunity() {
        News target = ownNews();

        assertThatThrownBy(() -> service.delete(MODERATOR_TWO, target.id())).isInstanceOf(NewsForbidden.class);

        assertThat(news.all()).hasSize(1);
    }

    @Test
    void aRegisteredUserCannotDelete() {
        News target = ownNews();

        assertThatThrownBy(() -> service.delete(REGISTERED_ONE, target.id())).isInstanceOf(NewsForbidden.class);

        assertThat(news.all()).hasSize(1);
    }

    @Test
    void logsOnlyTheIdentifiersAndNeverTheText() {
        News target = ownNews();
        try (LogCapture logs = new LogCapture(DeleteNewsService.class)) {
            service.delete(ADMINISTRATOR, target.id());

            assertThat(logs.events()).hasSize(1);
            var event = logs.events().getFirst();
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                    .containsExactlyInAnyOrder(tuple("newsId", target.id().value()),
                            tuple("authorKind", "COMMUNITY"), tuple("authorCommunityId", ONE.value()));
            assertThat(event.getFormattedMessage()).doesNotContain("Secret");
        }
    }
}
