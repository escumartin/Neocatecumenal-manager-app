package io.github.escumartin.neocatecumenal.news.domain;

import static io.github.escumartin.neocatecumenal.news.domain.NewsFixtures.COMMUNITY_ONE;
import static io.github.escumartin.neocatecumenal.news.domain.NewsFixtures.COMMUNITY_TWO;
import static io.github.escumartin.neocatecumenal.news.domain.NewsFixtures.newsBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class NewsPolicyTest {

    private static final NewsAuthor PARISH = new NewsAuthor.Parish();
    private static final NewsAuthor OF_ONE = new NewsAuthor.CommunityAuthor(COMMUNITY_ONE);
    private static final NewsAuthor OF_TWO = new NewsAuthor.CommunityAuthor(COMMUNITY_TWO);

    private final Actor administrator = new Actor(ActorRole.ADMINISTRATOR, COMMUNITY_ONE);
    private final Actor moderator = new Actor(ActorRole.MODERATOR, COMMUNITY_ONE);
    private final Actor registered = new Actor(ActorRole.REGISTERED, COMMUNITY_ONE);

    @Test
    void administratorCanCreateForParishAndAnyCommunity() {
        assertThatCode(() -> {
            NewsPolicy.requireCanCreate(administrator, PARISH);
            NewsPolicy.requireCanCreate(administrator, OF_ONE);
            NewsPolicy.requireCanCreate(administrator, OF_TWO);
        }).doesNotThrowAnyException();
    }

    @Test
    void moderatorCanCreateOnlyForTheirOwnCommunity() {
        assertThatCode(() -> NewsPolicy.requireCanCreate(moderator, OF_ONE)).doesNotThrowAnyException();
        assertThatThrownBy(() -> NewsPolicy.requireCanCreate(moderator, OF_TWO)).isInstanceOf(NewsForbidden.class);
        assertThatThrownBy(() -> NewsPolicy.requireCanCreate(moderator, PARISH)).isInstanceOf(NewsForbidden.class);
    }

    @Test
    void registeredCannotCreate() {
        assertThatThrownBy(() -> NewsPolicy.requireCanCreate(registered, OF_ONE)).isInstanceOf(NewsForbidden.class);
        assertThatThrownBy(() -> NewsPolicy.requireCanCreate(registered, PARISH)).isInstanceOf(NewsForbidden.class);
    }

    @Test
    void administratorCanManageAnyNews() {
        assertThat(NewsPolicy.canManage(Optional.of(administrator), newsBy(PARISH))).isTrue();
        assertThat(NewsPolicy.canManage(Optional.of(administrator), newsBy(OF_ONE))).isTrue();
        assertThat(NewsPolicy.canManage(Optional.of(administrator), newsBy(OF_TWO))).isTrue();
    }

    @Test
    void moderatorCanManageOnlyNewsOfTheirCommunity() {
        assertThat(NewsPolicy.canManage(Optional.of(moderator), newsBy(OF_ONE))).isTrue();
        assertThat(NewsPolicy.canManage(Optional.of(moderator), newsBy(OF_TWO))).isFalse();
        assertThat(NewsPolicy.canManage(Optional.of(moderator), newsBy(PARISH))).isFalse();
    }

    @Test
    void registeredCannotManageAnyNews() {
        assertThat(NewsPolicy.canManage(Optional.of(registered), newsBy(OF_ONE))).isFalse();
        assertThat(NewsPolicy.canManage(Optional.of(registered), newsBy(PARISH))).isFalse();
    }

    @Test
    void visitorCannotManageAnyNews() {
        assertThat(NewsPolicy.canManage(Optional.empty(), newsBy(OF_ONE))).isFalse();
        assertThat(NewsPolicy.canManage(Optional.empty(), newsBy(PARISH))).isFalse();
    }

    @Test
    void requireCanManageThrowsWhenTheActorCannotManage() {
        assertThatThrownBy(() -> NewsPolicy.requireCanManage(moderator, newsBy(OF_TWO)))
                .isInstanceOf(NewsForbidden.class);
        assertThatThrownBy(() -> NewsPolicy.requireCanManage(registered, newsBy(OF_ONE)))
                .isInstanceOf(NewsForbidden.class);
        assertThatCode(() -> NewsPolicy.requireCanManage(moderator, newsBy(OF_ONE))).doesNotThrowAnyException();
    }
}
