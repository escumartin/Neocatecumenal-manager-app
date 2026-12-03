package io.github.escumartin.neocatecumenal.news.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExcerptTest {

    @Test
    void keepsAShortBodyIntact() {
        assertThat(Excerpt.of("Reunión el jueves")).isEqualTo("Reunión el jueves");
    }

    @Test
    void keepsABodyOfExactlyTwoHundredCodePointsWithoutEllipsis() {
        String body = "a".repeat(200);

        assertThat(Excerpt.of(body)).isEqualTo(body);
    }

    @Test
    void replacesLineBreaksWithSpaces() {
        assertThat(Excerpt.of("uno\ndos\n\ntres")).isEqualTo("uno dos  tres");
    }

    @Test
    void cutsAtTheLastSpaceWithinTheLimitAndAppendsAnEllipsis() {
        String body = "palabra ".repeat(40);

        String excerpt = Excerpt.of(body);

        assertThat(excerpt).endsWith("palabra…");
        assertThat(excerpt.codePointCount(0, excerpt.length())).isLessThanOrEqualTo(201);
        assertThat(excerpt).doesNotContain("palabra …");
    }

    @Test
    void cutsAtTheLimitWhenThereIsNoSpaceAndAppendsAnEllipsis() {
        assertThat(Excerpt.of("a".repeat(300))).isEqualTo("a".repeat(200) + "…");
    }

    @Test
    void neverSplitsAnEmoji() {
        String excerpt = Excerpt.of("😀".repeat(300));

        assertThat(excerpt).isEqualTo("😀".repeat(200) + "…");
    }

    @Test
    void usesLineBreaksAsCutCandidates() {
        String body = "a".repeat(190) + "\n" + "b".repeat(50);

        assertThat(Excerpt.of(body)).isEqualTo("a".repeat(190) + "…");
    }
}
