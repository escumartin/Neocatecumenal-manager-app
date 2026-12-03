package io.github.escumartin.neocatecumenal.news.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorFilter;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsPage;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class NewsPersistenceIT {

    private static final Instant NOW = Instant.parse("2030-05-10T08:00:00Z");
    private static final Instant NO_CUTOFF = Instant.parse("2000-01-01T00:00:00Z");
    private static final CommunityId A = new CommunityId(UUID.randomUUID());
    private static final CommunityId B = new CommunityId(UUID.randomUUID());
    private static final NewsAuthor PARISH = new NewsAuthor.Parish();

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private NewsRepository news;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("truncate news");
    }

    private static News published(NewsId id, NewsAuthor author, String title, Instant at) {
        return News.publish(id, author, new NewsTitle(title), new NewsBody("Body of " + title), at);
    }

    private static News published(NewsAuthor author, String title, Instant at) {
        return published(new NewsId(UUID.randomUUID()), author, title, at);
    }

    private static NewsId id(int suffix) {
        return new NewsId(new UUID(0L, suffix));
    }

    private NewsPage page(AuthorFilter filter, int page, int size) {
        return news.page(filter, NO_CUTOFF, page, size);
    }

    @Test
    void savesAndReadsAParishNewsWithEveryField() {
        News saved = news.save(published(PARISH, "Parish notice", NOW));

        News read = news.find(saved.id(), NO_CUTOFF).orElseThrow();

        assertThat(read.id()).isEqualTo(saved.id());
        assertThat(read.author()).isEqualTo(PARISH);
        assertThat(read.title()).isEqualTo(new NewsTitle("Parish notice"));
        assertThat(read.body()).isEqualTo(new NewsBody("Body of Parish notice"));
        assertThat(read.publishedAt()).isEqualTo(NOW);
        assertThat(read.editedAt()).isEmpty();
        assertThat(read.version()).isZero();
    }

    @Test
    void savesAndReadsACommunityNews() {
        News saved = news.save(published(new NewsAuthor.CommunityAuthor(A), "Community notice", NOW));

        News read = news.find(saved.id(), NO_CUTOFF).orElseThrow();

        assertThat(read.author()).isEqualTo(new NewsAuthor.CommunityAuthor(A));
    }

    @Test
    void returnsEmptyForAnUnknownId() {
        assertThat(news.find(new NewsId(UUID.randomUUID()), NO_CUTOFF)).isEmpty();
    }

    @Test
    void editingPersistsTheTextsTheEditionInstantAndTheNextVersion() {
        News saved = news.save(published(PARISH, "Old title", NOW));
        News loaded = news.find(saved.id(), NO_CUTOFF).orElseThrow();
        Instant editedAt = NOW.plusSeconds(3600);
        loaded.edit(0, new NewsTitle("New title"), new NewsBody("New body"), editedAt);

        News edited = news.save(loaded);

        News read = news.find(saved.id(), NO_CUTOFF).orElseThrow();
        assertThat(edited.version()).isEqualTo(1);
        assertThat(read.title()).isEqualTo(new NewsTitle("New title"));
        assertThat(read.body()).isEqualTo(new NewsBody("New body"));
        assertThat(read.editedAt()).contains(editedAt);
        assertThat(read.publishedAt()).isEqualTo(NOW);
        assertThat(read.version()).isEqualTo(1);
    }

    @Test
    void savingAnEditionOfADeletedNewsFailsWithConcurrentModification() {
        News saved = news.save(published(PARISH, "Title", NOW));
        News loaded = news.find(saved.id(), NO_CUTOFF).orElseThrow();
        loaded.edit(0, new NewsTitle("New"), new NewsBody("New body"), NOW.plusSeconds(60));
        news.delete(saved.id());

        assertThatThrownBy(() -> news.save(loaded)).isInstanceOf(ConcurrentModification.class);
    }

    @Test
    void aStaleEditionFailsWithConcurrentModification() {
        News saved = news.save(published(PARISH, "Title", NOW));
        News first = news.find(saved.id(), NO_CUTOFF).orElseThrow();
        News second = news.find(saved.id(), NO_CUTOFF).orElseThrow();
        first.edit(0, new NewsTitle("First"), new NewsBody("First body"), NOW.plusSeconds(60));
        second.edit(0, new NewsTitle("Second"), new NewsBody("Second body"), NOW.plusSeconds(120));
        news.save(first);

        assertThatThrownBy(() -> news.save(second)).isInstanceOf(ConcurrentModification.class);

        assertThat(news.find(saved.id(), NO_CUTOFF).orElseThrow().title()).isEqualTo(new NewsTitle("First"));
    }

    @Test
    void findIgnoresNewsPublishedBeforeTheCutoff() {
        News old = news.save(published(PARISH, "Old", NOW));

        assertThat(news.find(old.id(), NOW.plusSeconds(1))).isEmpty();
        assertThat(news.find(old.id(), NOW)).isPresent();
    }

    @Test
    void pageOrdersByPublicationDescendingThenIdDescending() {
        news.save(published(id(1), PARISH, "Oldest", NOW));
        news.save(published(id(2), PARISH, "Tie low id", NOW.plusSeconds(60)));
        news.save(published(id(3), PARISH, "Tie high id", NOW.plusSeconds(60)));
        news.save(published(id(4), PARISH, "Newest", NOW.plusSeconds(120)));

        NewsPage result = page(new AuthorFilter.Any(), 0, 20);

        assertThat(result.items()).extracting(item -> item.title().value())
                .containsExactly("Newest", "Tie high id", "Tie low id", "Oldest");
        assertThat(result.totalItems()).isEqualTo(4);
    }

    @Test
    void pageSplitsIntoPagesOfTwenty() {
        for (int index = 1; index <= 25; index++) {
            news.save(published(id(index), PARISH, "News " + index, NOW.plusSeconds(index)));
        }

        NewsPage first = page(new AuthorFilter.Any(), 0, 20);
        NewsPage second = page(new AuthorFilter.Any(), 1, 20);

        assertThat(first.items()).hasSize(20);
        assertThat(second.items()).hasSize(5);
        assertThat(first.totalItems()).isEqualTo(25);
        assertThat(second.page()).isEqualTo(1);
        assertThat(second.size()).isEqualTo(20);
        assertThat(first.items().getFirst().title().value()).isEqualTo("News 25");
        assertThat(second.items().getLast().title().value()).isEqualTo("News 1");
    }

    @Test
    void pageBeyondTheLastIsEmptyWithTheTotal() {
        news.save(published(PARISH, "Only", NOW));

        NewsPage result = page(new AuthorFilter.Any(), 3, 20);

        assertThat(result.items()).isEmpty();
        assertThat(result.totalItems()).isEqualTo(1);
    }

    @Test
    void pageIgnoresNewsPublishedBeforeTheCutoff() {
        news.save(published(PARISH, "Old", NOW));
        news.save(published(PARISH, "Recent", NOW.plusSeconds(3600)));

        NewsPage result = news.page(new AuthorFilter.Any(), NOW.plusSeconds(60), 0, 20);

        assertThat(result.items()).extracting(item -> item.title().value()).containsExactly("Recent");
        assertThat(result.totalItems()).isEqualTo(1);
    }

    @Test
    void parishOnlyFilterReturnsOnlyParishNews() {
        news.save(published(PARISH, "Parish", NOW));
        news.save(published(new NewsAuthor.CommunityAuthor(A), "Community A", NOW.plusSeconds(1)));

        NewsPage result = page(new AuthorFilter.ParishOnly(), 0, 20);

        assertThat(result.items()).extracting(item -> item.title().value()).containsExactly("Parish");
        assertThat(result.totalItems()).isEqualTo(1);
    }

    @Test
    void ofCommunityFilterReturnsOnlyThatCommunity() {
        news.save(published(PARISH, "Parish", NOW));
        news.save(published(new NewsAuthor.CommunityAuthor(A), "Community A", NOW.plusSeconds(1)));
        news.save(published(new NewsAuthor.CommunityAuthor(B), "Community B", NOW.plusSeconds(2)));

        NewsPage result = page(new AuthorFilter.OfCommunity(A), 0, 20);

        assertThat(result.items()).extracting(item -> item.title().value()).containsExactly("Community A");
        assertThat(result.totalItems()).isEqualTo(1);
    }

    @Test
    void ofCommunityFilterForAnUnknownCommunityIsAnEmptyPage() {
        news.save(published(PARISH, "Parish", NOW));

        NewsPage result = page(new AuthorFilter.OfCommunity(new CommunityId(UUID.randomUUID())), 0, 20);

        assertThat(result.items()).isEmpty();
        assertThat(result.totalItems()).isZero();
    }

    @Test
    void deleteRemovesOnlyThatNews() {
        News keep = news.save(published(PARISH, "Keep", NOW));
        News drop = news.save(published(PARISH, "Drop", NOW));

        news.delete(drop.id());

        assertThat(news.find(drop.id(), NO_CUTOFF)).isEmpty();
        assertThat(news.find(keep.id(), NO_CUTOFF)).isPresent();
    }

    @Test
    void deletingAnUnknownNewsDoesNothing() {
        news.save(published(PARISH, "Keep", NOW));

        news.delete(new NewsId(UUID.randomUUID()));

        assertThat(page(new AuthorFilter.Any(), 0, 20).totalItems()).isEqualTo(1);
    }

    @Test
    void deleteByCommunityRemovesItsNewsAndReturnsTheCount() {
        news.save(published(new NewsAuthor.CommunityAuthor(A), "A one", NOW));
        news.save(published(new NewsAuthor.CommunityAuthor(A), "A two", NOW));
        news.save(published(new NewsAuthor.CommunityAuthor(B), "B", NOW));
        news.save(published(PARISH, "Parish", NOW));

        int removed = news.deleteByCommunity(A);

        assertThat(removed).isEqualTo(2);
        assertThat(page(new AuthorFilter.Any(), 0, 20).items()).extracting(item -> item.title().value())
                .containsExactlyInAnyOrder("B", "Parish");
    }

    @Test
    void deleteByCommunityWithoutNewsReturnsZero() {
        news.save(published(PARISH, "Parish", NOW));

        assertThat(news.deleteByCommunity(A)).isZero();
    }

    @Test
    void deletePublishedBeforeRemovesStrictlyOlderNewsAndReturnsTheCount() {
        news.save(published(PARISH, "Expired", NOW.minusSeconds(1)));
        news.save(published(new NewsAuthor.CommunityAuthor(A), "Expired community", NOW.minusSeconds(10)));
        news.save(published(PARISH, "Boundary", NOW));
        news.save(published(PARISH, "Recent", NOW.plusSeconds(1)));

        int removed = news.deletePublishedBefore(NOW);

        assertThat(removed).isEqualTo(2);
        assertThat(page(new AuthorFilter.Any(), 0, 20).items()).extracting(item -> item.title().value())
                .containsExactly("Recent", "Boundary");
    }

    @Test
    void deletePublishedBeforeWithNothingExpiredReturnsZero() {
        news.save(published(PARISH, "Recent", NOW));

        assertThat(news.deletePublishedBefore(NOW)).isZero();
    }

    @Test
    void roundTripsTextsWithEmojiAndLineBreaks() {
        News saved = news.save(News.publish(new NewsId(UUID.randomUUID()), PARISH, new NewsTitle("Fiesta 🎉"),
                new NewsBody("Line one\nLine two\t<b>tag</b>"), NOW));

        Optional<News> read = news.find(saved.id(), NO_CUTOFF);

        assertThat(read).isPresent();
        assertThat(read.get().title().value()).isEqualTo("Fiesta 🎉");
        assertThat(read.get().body().value()).isEqualTo("Line one\nLine two\t<b>tag</b>");
    }
}
