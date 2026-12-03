package io.github.escumartin.neocatecumenal.news.domain;

import static io.github.escumartin.neocatecumenal.news.domain.NewsFixtures.COMMUNITY_ONE;
import static io.github.escumartin.neocatecumenal.news.domain.NewsFixtures.PUBLISHED_AT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NewsTest {

    private static final Instant LATER = PUBLISHED_AT.plusSeconds(3600);

    private final NewsId id = new NewsId(UUID.randomUUID());
    private final NewsAuthor author = new NewsAuthor.CommunityAuthor(COMMUNITY_ONE);

    @Test
    void publishesWithTheGivenInstantNoEditAndVersionZero() {
        News news = News.publish(id, author, new NewsTitle("Aviso"), new NewsBody("Texto"), PUBLISHED_AT);

        assertThat(news.id()).isEqualTo(id);
        assertThat(news.author()).isEqualTo(author);
        assertThat(news.title().value()).isEqualTo("Aviso");
        assertThat(news.body().value()).isEqualTo("Texto");
        assertThat(news.publishedAt()).isEqualTo(PUBLISHED_AT);
        assertThat(news.editedAt()).isEmpty();
        assertThat(news.version()).isZero();
    }

    @Test
    void editWithChangesUpdatesTextsEditedAtAndVersionKeepingAuthorAndPublication() {
        News news = News.publish(id, author, new NewsTitle("Aviso"), new NewsBody("Texto"), PUBLISHED_AT);

        news.edit(0, new NewsTitle("Nuevo"), new NewsBody("Texto"), LATER);

        assertThat(news.title().value()).isEqualTo("Nuevo");
        assertThat(news.editedAt()).contains(LATER);
        assertThat(news.version()).isEqualTo(1);
        assertThat(news.author()).isEqualTo(author);
        assertThat(news.publishedAt()).isEqualTo(PUBLISHED_AT);
    }

    @Test
    void editWithoutChangesIsANoOp() {
        News news = News.publish(id, author, new NewsTitle("Aviso"), new NewsBody("Texto"), PUBLISHED_AT);

        boolean changed = news.edit(0, new NewsTitle("Aviso"), new NewsBody("Texto"), LATER);

        assertThat(changed).isFalse();
        assertThat(news.editedAt()).isEmpty();
        assertThat(news.version()).isZero();
    }

    @Test
    void editWithChangesReportsTheChange() {
        News news = News.publish(id, author, new NewsTitle("Aviso"), new NewsBody("Texto"), PUBLISHED_AT);

        boolean changed = news.edit(0, new NewsTitle("Nuevo"), new NewsBody("Texto"), LATER);

        assertThat(changed).isTrue();
    }

    @Test
    void editWithAStaleVersionIsRejected() {
        News news = News.publish(id, author, new NewsTitle("Aviso"), new NewsBody("Texto"), PUBLISHED_AT);
        news.edit(0, new NewsTitle("Nuevo"), new NewsBody("Texto"), LATER);

        assertThatThrownBy(() -> news.edit(0, new NewsTitle("Otro"), new NewsBody("Texto"), LATER))
                .isInstanceOf(ConcurrentModification.class);
        assertThat(news.version()).isEqualTo(1);
    }

    @Test
    void editWithAStaleVersionIsRejectedEvenWithoutChanges() {
        News news = News.publish(id, author, new NewsTitle("Aviso"), new NewsBody("Texto"), PUBLISHED_AT);

        assertThatThrownBy(() -> news.edit(5, new NewsTitle("Aviso"), new NewsBody("Texto"), LATER))
                .isInstanceOf(ConcurrentModification.class);
    }

    @Test
    void restoreRebuildsWithoutValidatingPublicationDate() {
        Instant ancient = Instant.parse("1990-01-01T00:00:00Z");

        News news = News.restore(id, new NewsAuthor.Parish(), new NewsTitle("Aviso"), new NewsBody("Texto"),
                ancient, Optional.of(LATER), 7);

        assertThat(news.publishedAt()).isEqualTo(ancient);
        assertThat(news.editedAt()).contains(LATER);
        assertThat(news.version()).isEqualTo(7);
        assertThat(news.author()).isEqualTo(new NewsAuthor.Parish());
    }

    @Test
    void isExpiredOnlyWhenPublishedStrictlyBeforeTheCutoff() {
        News news = News.publish(id, author, new NewsTitle("Aviso"), new NewsBody("Texto"), PUBLISHED_AT);

        assertThat(news.isExpired(PUBLISHED_AT.plusMillis(1))).isTrue();
        assertThat(news.isExpired(PUBLISHED_AT)).isFalse();
        assertThat(news.isExpired(PUBLISHED_AT.minusMillis(1))).isFalse();
    }
}
