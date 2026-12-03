package io.github.escumartin.neocatecumenal.news.application;

import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.ADMINISTRATOR;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.CLOCK;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.DEACTIVATED;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.NOW;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.ONE;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.TWO;
import static io.github.escumartin.neocatecumenal.news.application.NewsApplicationFixtures.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorLabel;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNewsCommand.AuthorKind;
import io.github.escumartin.neocatecumenal.news.application.service.DeleteNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.EditNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.PublishNewsService;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsFieldInvalid;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdministratorNewsServicesTest {

    private static final Instant PUBLISHED_AT = NOW.minusSeconds(3600);

    private InMemoryNewsRepository news;
    private PublishNewsService publish;
    private EditNewsService edit;
    private DeleteNewsService delete;

    @BeforeEach
    void setUp() {
        news = new InMemoryNewsRepository();
        FakeCommunityDirectory directory = NewsApplicationFixtures.directory(new ArrayList<>());
        publish = new PublishNewsService(news, directory, CLOCK);
        edit = new EditNewsService(news, directory, CLOCK);
        delete = new DeleteNewsService(news, CLOCK);
    }

    private static PublishNewsCommand command(Optional<AuthorKind> kind, Optional<CommunityId> community) {
        return new PublishNewsCommand(kind, community, "Notice", "Body");
    }

    private News stored(NewsAuthor author) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle("Title"),
                new NewsBody("Body"), PUBLISHED_AT));
    }

    @Test
    void publishesAsTheParish() {
        NewsView view = publish.publish(ADMINISTRATOR, command(Optional.of(AuthorKind.PARISH), Optional.empty()));

        assertThat(view.authorLabel()).isEqualTo(new AuthorLabel.Parish());
        assertThat(view.canManage()).isTrue();
        assertThat(news.all()).hasSize(1);
    }

    @Test
    void publishesAsAnExistingCommunityOtherThanTheirOwn() {
        NewsView view = publish.publish(ADMINISTRATOR,
                command(Optional.of(AuthorKind.COMMUNITY), Optional.of(TWO)));

        assertThat(view.authorLabel()).isEqualTo(new AuthorLabel.CommunityNumber(TWO, 7));
    }

    @Test
    void aCommunityAuthorWithoutCommunityIsRejected() {
        assertThatThrownBy(() -> publish.publish(ADMINISTRATOR,
                command(Optional.of(AuthorKind.COMMUNITY), Optional.empty())))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("COMMUNITY_REQUIRED");
                });
        assertThatThrownBy(() -> publish.publish(ADMINISTRATOR, command(Optional.empty(), Optional.empty())))
                .isInstanceOfSatisfying(NewsFieldInvalid.class,
                        failure -> assertThat(failure.code()).isEqualTo("COMMUNITY_REQUIRED"));
        assertThat(news.all()).isEmpty();
    }

    @Test
    void aParishAuthorWithACommunityIsRejected() {
        assertThatThrownBy(() -> publish.publish(ADMINISTRATOR,
                command(Optional.of(AuthorKind.PARISH), Optional.of(ONE))))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("FIELD_NOT_ALLOWED");
                });
        assertThat(news.all()).isEmpty();
    }

    @Test
    void anUnknownCommunityIsRejected() {
        assertThatThrownBy(() -> publish.publish(ADMINISTRATOR,
                command(Optional.of(AuthorKind.COMMUNITY), Optional.of(UNKNOWN))))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("COMMUNITY_NOT_FOUND");
                });
        assertThat(news.all()).isEmpty();
    }

    @Test
    void aDeactivatedCommunityIsRejected() {
        assertThatThrownBy(() -> publish.publish(ADMINISTRATOR,
                command(Optional.of(AuthorKind.COMMUNITY), Optional.of(DEACTIVATED))))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("communityId");
                    assertThat(failure.code()).isEqualTo("COMMUNITY_DEACTIVATED");
                });
        assertThat(news.all()).isEmpty();
    }

    @Test
    void editsTheNewsOfAnyAuthorWithoutChangingAuthorOrPublicationInstant() {
        News parish = stored(new NewsAuthor.Parish());
        News community = stored(new NewsAuthor.CommunityAuthor(TWO));

        NewsView parishView = edit.edit(ADMINISTRATOR, new EditNewsCommand(parish.id(), 0, "New", "New"));
        NewsView communityView = edit.edit(ADMINISTRATOR, new EditNewsCommand(community.id(), 0, "New", "New"));

        assertThat(parishView.authorLabel()).isEqualTo(new AuthorLabel.Parish());
        assertThat(parishView.publishedAt()).isEqualTo(PUBLISHED_AT);
        assertThat(communityView.authorLabel()).isEqualTo(new AuthorLabel.CommunityNumber(TWO, 7));
        assertThat(communityView.publishedAt()).isEqualTo(PUBLISHED_AT);
    }

    @Test
    void deletesTheNewsOfAnyAuthor() {
        News parish = stored(new NewsAuthor.Parish());
        News community = stored(new NewsAuthor.CommunityAuthor(TWO));

        delete.delete(ADMINISTRATOR, parish.id());
        delete.delete(ADMINISTRATOR, community.id());

        assertThat(news.all()).isEmpty();
    }
}
