package io.github.escumartin.neocatecumenal.news.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorFilter;
import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorLabel;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsSummaryPage;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsSummaryView;
import io.github.escumartin.neocatecumenal.news.application.service.ListNewsService;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ListNewsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final CommunityId ONE = new CommunityId(UUID.randomUUID());
    private static final CommunityId TWO = new CommunityId(UUID.randomUUID());
    private static final NewsAuthor PARISH = new NewsAuthor.Parish();

    private InMemoryNewsRepository news;
    private FakeCommunityDirectory directory;
    private ListNewsService service;

    @BeforeEach
    void setUp() {
        news = new InMemoryNewsRepository();
        directory = new FakeCommunityDirectory();
        directory.add(ONE, 1);
        directory.add(TWO, 7);
        service = new ListNewsService(news, directory, Clock.fixed(NOW, ZoneId.of("UTC")));
    }

    private News publish(NewsAuthor author, String title, String body, Instant at) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle(title), new NewsBody(body),
                at));
    }

    private NewsSummaryPage listAll(Optional<Actor> actor, int page, int size) {
        return service.list(actor, new AuthorFilter.Any(), page, size);
    }

    @Test
    void listsTheNewestFirst() {
        publish(PARISH, "Older", "Body", NOW.minusSeconds(300));
        publish(PARISH, "Newest", "Body", NOW.minusSeconds(10));
        publish(PARISH, "Middle", "Body", NOW.minusSeconds(100));

        assertThat(listAll(Optional.empty(), 0, 20).items()).extracting(NewsSummaryView::title)
                .containsExactly("Newest", "Middle", "Older");
    }

    @Test
    void honoursPageAndSizeAndReportsTheTotal() {
        for (int index = 0; index < 5; index++) {
            publish(PARISH, "News " + index, "Body", NOW.minusSeconds(index + 1));
        }

        NewsSummaryPage page = listAll(Optional.empty(), 1, 2);

        assertThat(page.items()).extracting(NewsSummaryView::title).containsExactly("News 2", "News 3");
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalItems()).isEqualTo(5);
    }

    @Test
    void labelsParishAndCommunityNumbers() {
        publish(PARISH, "From parish", "Body", NOW.minusSeconds(30));
        publish(new NewsAuthor.CommunityAuthor(TWO), "From seven", "Body", NOW.minusSeconds(20));

        assertThat(listAll(Optional.empty(), 0, 20).items()).extracting(NewsSummaryView::authorLabel)
                .containsExactly(new AuthorLabel.CommunityNumber(TWO, 7), new AuthorLabel.Parish());
    }

    @Test
    void asksForTheCommunityNumbersOnceForTheWholePage() {
        publish(new NewsAuthor.CommunityAuthor(ONE), "A", "Body", NOW.minusSeconds(30));
        publish(new NewsAuthor.CommunityAuthor(TWO), "B", "Body", NOW.minusSeconds(20));
        publish(new NewsAuthor.CommunityAuthor(ONE), "C", "Body", NOW.minusSeconds(10));

        listAll(Optional.empty(), 0, 20);

        assertThat(directory.numbersCalls()).isEqualTo(1);
    }

    @Test
    void includesAFlattenedExcerptOfTheBody() {
        publish(PARISH, "Title", "First line\nSecond line", NOW.minusSeconds(10));

        assertThat(listAll(Optional.empty(), 0, 20).items().get(0).excerpt()).isEqualTo("First line Second line");
    }

    @Test
    void cutsLongBodiesInTheExcerpt() {
        publish(PARISH, "Title", "word ".repeat(100).strip(), NOW.minusSeconds(10));

        assertThat(listAll(Optional.empty(), 0, 20).items().get(0).excerpt()).endsWith("…").hasSizeLessThan(202);
    }

    @Test
    void filtersByParishOnly() {
        publish(PARISH, "Parish", "Body", NOW.minusSeconds(30));
        publish(new NewsAuthor.CommunityAuthor(ONE), "Community", "Body", NOW.minusSeconds(20));

        NewsSummaryPage page = service.list(Optional.empty(), new AuthorFilter.ParishOnly(), 0, 20);

        assertThat(page.items()).extracting(NewsSummaryView::title).containsExactly("Parish");
    }

    @Test
    void filtersByCommunity() {
        publish(PARISH, "Parish", "Body", NOW.minusSeconds(30));
        publish(new NewsAuthor.CommunityAuthor(ONE), "One", "Body", NOW.minusSeconds(20));
        publish(new NewsAuthor.CommunityAuthor(TWO), "Two", "Body", NOW.minusSeconds(10));

        NewsSummaryPage page = service.list(Optional.empty(), new AuthorFilter.OfCommunity(TWO), 0, 20);

        assertThat(page.items()).extracting(NewsSummaryView::title).containsExactly("Two");
    }

    @Test
    void anonymousAndRegisteredUsersCannotManage() {
        publish(new NewsAuthor.CommunityAuthor(ONE), "One", "Body", NOW.minusSeconds(10));

        assertThat(listAll(Optional.empty(), 0, 20).items()).extracting(NewsSummaryView::canManage)
                .containsExactly(false);
        assertThat(listAll(Optional.of(new Actor(ActorRole.REGISTERED, ONE)), 0, 20).items())
                .extracting(NewsSummaryView::canManage).containsExactly(false);
    }

    @Test
    void aModeratorManagesOnlyTheNewsOfTheirCommunity() {
        publish(PARISH, "Parish", "Body", NOW.minusSeconds(30));
        publish(new NewsAuthor.CommunityAuthor(ONE), "One", "Body", NOW.minusSeconds(20));
        publish(new NewsAuthor.CommunityAuthor(TWO), "Two", "Body", NOW.minusSeconds(10));

        assertThat(listAll(Optional.of(new Actor(ActorRole.MODERATOR, ONE)), 0, 20).items())
                .extracting(NewsSummaryView::title, NewsSummaryView::canManage)
                .containsExactly(tuple("Two", false),
                        tuple("One", true),
                        tuple("Parish", false));
    }

    @Test
    void anAdministratorManagesEverything() {
        publish(PARISH, "Parish", "Body", NOW.minusSeconds(30));
        publish(new NewsAuthor.CommunityAuthor(TWO), "Two", "Body", NOW.minusSeconds(10));

        assertThat(listAll(Optional.of(new Actor(ActorRole.ADMINISTRATOR, ONE)), 0, 20).items())
                .extracting(NewsSummaryView::canManage).containsExactly(true, true);
    }

    @Test
    void hidesNewsPublishedMoreThanOneYearAgo() {
        publish(PARISH, "Expired", "Body", NOW.minusSeconds(366L * 24 * 3600));
        publish(PARISH, "Alive", "Body", NOW.minusSeconds(364L * 24 * 3600));

        NewsSummaryPage page = listAll(Optional.empty(), 0, 20);

        assertThat(page.items()).extracting(NewsSummaryView::title).containsExactly("Alive");
        assertThat(page.totalItems()).isEqualTo(1);
    }

    @Test
    void returnsAnEmptyPageWhenThereIsNothing() {
        NewsSummaryPage page = listAll(Optional.empty(), 0, 20);

        assertThat(page.items()).isEmpty();
        assertThat(page.totalItems()).isZero();
    }
}
