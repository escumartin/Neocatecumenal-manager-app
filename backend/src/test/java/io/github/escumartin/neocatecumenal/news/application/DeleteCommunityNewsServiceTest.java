package io.github.escumartin.neocatecumenal.news.application;

import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.NOW;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.ONE;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.TWO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.escumartin.neocatecumenal.news.application.service.DeleteCommunityNewsService;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DeleteCommunityNewsServiceTest {

    private InMemoryNewsRepository news;
    private DeleteCommunityNewsService service;

    @BeforeEach
    void setUp() {
        news = new InMemoryNewsRepository();
        service = new DeleteCommunityNewsService(news);
    }

    private News stored(NewsAuthor author) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle("Secret title"),
                new NewsBody("Secret body"), NOW.minusSeconds(60)));
    }

    private News of(CommunityId community) {
        return stored(new NewsAuthor.CommunityAuthor(community));
    }

    @Test
    void deletesEveryNewsItemOfTheCommunityAndReturnsHowManyWereDeleted() {
        of(ONE);
        of(ONE);

        int deleted = service.deleteFor(ONE);

        assertThat(deleted).isEqualTo(2);
        assertThat(news.all()).isEmpty();
    }

    @Test
    void keepsTheNewsOfOtherCommunitiesAndOfTheParish() {
        of(ONE);
        News other = of(TWO);
        News parish = stored(new NewsAuthor.Parish());

        service.deleteFor(ONE);

        assertThat(news.all()).containsExactlyInAnyOrder(other, parish);
    }

    @Test
    void aCommunityWithoutNewsDeletesNothing() {
        of(TWO);

        assertThat(service.deleteFor(ONE)).isZero();
        assertThat(news.all()).hasSize(1);
    }

    @Test
    void logsOnlyTheCommunityIdAndTheCountAndNeverTheText() {
        of(ONE);
        try (LogCapture logs = new LogCapture(DeleteCommunityNewsService.class)) {
            service.deleteFor(ONE);

            assertThat(logs.events()).hasSize(1);
            var event = logs.events().getFirst();
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                    .containsExactlyInAnyOrder(tuple("communityId", ONE.value()), tuple("deletedCount", 1));
            assertThat(event.getFormattedMessage()).doesNotContain("Secret");
        }
    }
}
