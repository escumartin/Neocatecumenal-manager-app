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

import io.github.escumartin.neocatecumenal.news.application.port.in.AuthorLabel;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.in.NewsView;
import io.github.escumartin.neocatecumenal.news.application.service.EditNewsService;
import io.github.escumartin.neocatecumenal.news.domain.ConcurrentModification;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsFieldInvalid;
import io.github.escumartin.neocatecumenal.news.domain.NewsForbidden;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EditNewsServiceTest {

    private static final Instant PUBLISHED_AT = NOW.minusSeconds(3600);

    private List<String> trace;
    private InMemoryNewsRepository news;
    private EditNewsService service;

    @BeforeEach
    void setUp() {
        trace = new ArrayList<>();
        news = new InMemoryNewsRepository(trace);
        service = new EditNewsService(news, NewsApplicationFixtures.directory(new ArrayList<>()), CLOCK);
    }

    private News stored(NewsAuthor author, Instant at) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), author, new NewsTitle("Title"),
                new NewsBody("Body"), at));
    }

    private News ownNews() {
        return stored(new NewsAuthor.CommunityAuthor(ONE), PUBLISHED_AT);
    }

    private static EditNewsCommand edit(News target, long version, String title, String body) {
        return new EditNewsCommand(target.id(), version, title, body);
    }

    @Test
    void editsTheTextKeepingTheAuthorAndThePublicationInstant() {
        News target = ownNews();

        NewsView view = service.edit(MODERATOR_ONE, edit(target, 0, "New title", "New body"));

        assertThat(view.title()).isEqualTo("New title");
        assertThat(view.body()).isEqualTo("New body");
        assertThat(view.authorLabel()).isEqualTo(new AuthorLabel.CommunityNumber(ONE, 1));
        assertThat(view.publishedAt()).isEqualTo(PUBLISHED_AT);
        assertThat(view.editedAt()).contains(NOW);
        assertThat(view.version()).isEqualTo(1);
        assertThat(view.canManage()).isTrue();
    }

    @Test
    void anEditWithoutChangesLeavesTheEditionInstantAndVersionUntouched() {
        News target = ownNews();

        NewsView view = service.edit(MODERATOR_ONE, edit(target, 0, "Title", "Body"));

        assertThat(view.editedAt()).isEmpty();
        assertThat(view.version()).isZero();
    }

    @Test
    void anEditWithoutChangesDoesNotSave() {
        News target = ownNews();
        trace.clear();

        service.edit(MODERATOR_ONE, edit(target, 0, "Title", "Body"));

        assertThat(trace).isEmpty();
    }

    @Test
    void anEditWithChangesSavesOnce() {
        News target = ownNews();
        trace.clear();

        service.edit(MODERATOR_ONE, edit(target, 0, "New title", "Body"));

        assertThat(trace).containsExactly("save");
    }

    @Test
    void anUnknownNewsItemIsNotFound() {
        assertThatThrownBy(() -> service.edit(MODERATOR_ONE,
                new EditNewsCommand(new NewsId(UUID.randomUUID()), 0, "Title", "Body")))
                .isInstanceOf(NewsNotFound.class);
    }

    @Test
    void anExpiredNewsItemIsNotFound() {
        News expired = stored(new NewsAuthor.CommunityAuthor(ONE), NOW.minusSeconds(400L * 24 * 3600));

        assertThatThrownBy(() -> service.edit(MODERATOR_ONE, edit(expired, 0, "Title", "Body")))
                .isInstanceOf(NewsNotFound.class);
    }

    @Test
    void notFoundComesBeforeForbidden() {
        assertThatThrownBy(() -> service.edit(REGISTERED_ONE,
                new EditNewsCommand(new NewsId(UUID.randomUUID()), 0, "", "")))
                .isInstanceOf(NewsNotFound.class);
    }

    @Test
    void forbiddenComesBeforeValidationAndConflict() {
        News target = ownNews();

        assertThatThrownBy(() -> service.edit(MODERATOR_TWO, edit(target, 99, " ", "Body")))
                .isInstanceOf(NewsForbidden.class);
    }

    @Test
    void validationComesBeforeConflict() {
        News target = ownNews();

        assertThatThrownBy(() -> service.edit(MODERATOR_ONE, edit(target, 99, " ", "Body")))
                .isInstanceOfSatisfying(NewsFieldInvalid.class, failure -> {
                    assertThat(failure.field()).isEqualTo("title");
                    assertThat(failure.code()).isEqualTo("REQUIRED");
                });
    }

    @Test
    void aStaleVersionIsAConflictAndChangesNothing() {
        News target = ownNews();

        assertThatThrownBy(() -> service.edit(MODERATOR_ONE, edit(target, 5, "New title", "New body")))
                .isInstanceOf(ConcurrentModification.class);

        assertThat(news.all().getFirst().title().value()).isEqualTo("Title");
    }

    @Test
    void aModeratorCannotEditParishNews() {
        News target = stored(new NewsAuthor.Parish(), PUBLISHED_AT);

        assertThatThrownBy(() -> service.edit(MODERATOR_ONE, edit(target, 0, "New", "New")))
                .isInstanceOf(NewsForbidden.class);
    }

    @Test
    void aRegisteredUserCannotEdit() {
        News target = ownNews();

        assertThatThrownBy(() -> service.edit(REGISTERED_ONE, edit(target, 0, "New", "New")))
                .isInstanceOf(NewsForbidden.class);
    }

    @Test
    void aModeratorWhoMovedToAnotherCommunityLosesManagement() {
        News target = ownNews();

        assertThatThrownBy(() -> service.edit(MODERATOR_TWO, edit(target, 0, "New", "New")))
                .isInstanceOf(NewsForbidden.class);
    }

    @Test
    void anAdministratorEditsAnyAuthorWithoutChangingIt() {
        News parish = stored(new NewsAuthor.Parish(), PUBLISHED_AT);

        NewsView view = service.edit(ADMINISTRATOR, edit(parish, 0, "New", "New"));

        assertThat(view.authorLabel()).isEqualTo(new AuthorLabel.Parish());
        assertThat(view.publishedAt()).isEqualTo(PUBLISHED_AT);
    }

    @Test
    void logsOnlyTheIdentifiersAndNeverTheText() {
        News target = ownNews();
        try (LogCapture logs = new LogCapture(EditNewsService.class)) {
            service.edit(MODERATOR_ONE, edit(target, 0, "Secret title", "Secret body"));

            assertThat(logs.events()).hasSize(1);
            var event = logs.events().getFirst();
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                    .containsExactlyInAnyOrder(tuple("newsId", target.id().value()),
                            tuple("authorKind", "COMMUNITY"), tuple("authorCommunityId", ONE.value()));
            assertThat(event.getFormattedMessage()).doesNotContain("Secret");
        }
    }

    @Test
    void aParishEditionLogsTheKindWithoutACommunityId() {
        News parish = stored(new NewsAuthor.Parish(), PUBLISHED_AT);
        try (LogCapture logs = new LogCapture(EditNewsService.class)) {
            service.edit(ADMINISTRATOR, edit(parish, 0, "New", "New"));

            assertThat(logs.events().getFirst().getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                    .containsExactlyInAnyOrder(tuple("newsId", parish.id().value()), tuple("authorKind", "PARISH"));
        }
    }
}
