package io.github.escumartin.neocatecumenal.news.application;

import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.CLOCK;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.NOW;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.ONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.escumartin.neocatecumenal.news.application.service.PurgeExpiredNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.RetentionCutoff;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PurgeExpiredNewsServiceTest {

    private InMemoryNewsRepository news;
    private PurgeExpiredNewsService service;

    @BeforeEach
    void setUp() {
        news = new InMemoryNewsRepository();
        service = new PurgeExpiredNewsService(news, CLOCK);
    }

    private News publishedAt(Instant at) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), new NewsAuthor.CommunityAuthor(ONE),
                new NewsTitle("Secret title"), new NewsBody("Secret body"), at));
    }

    @Test
    void deletesTheNewsPublishedBeforeTheRetentionCutoff() {
        publishedAt(RetentionCutoff.at(CLOCK).minusSeconds(1));

        service.purge();

        assertThat(news.all()).isEmpty();
    }

    @Test
    void keepsTheNewsPublishedAtOrAfterTheRetentionCutoff() {
        News boundary = publishedAt(RetentionCutoff.at(CLOCK));
        News recent = publishedAt(NOW.minusSeconds(60));

        service.purge();

        assertThat(news.all()).containsExactlyInAnyOrder(boundary, recent);
    }

    @Test
    void logsOnlyTheNumberOfDeletedNews() {
        publishedAt(RetentionCutoff.at(CLOCK).minusSeconds(1));
        publishedAt(RetentionCutoff.at(CLOCK).minusSeconds(2));
        try (LogCapture logs = new LogCapture(PurgeExpiredNewsService.class)) {
            service.purge();

            assertThat(logs.events()).hasSize(1);
            var event = logs.events().getFirst();
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                    .containsExactly(tuple("deletedCount", 2));
            assertThat(event.getFormattedMessage()).doesNotContain("Secret");
        }
    }

    @Test
    void logsNothingWhenNothingExpired() {
        publishedAt(NOW.minusSeconds(60));
        try (LogCapture logs = new LogCapture(PurgeExpiredNewsService.class)) {
            service.purge();

            assertThat(logs.events()).isEmpty();
        }
    }
}
