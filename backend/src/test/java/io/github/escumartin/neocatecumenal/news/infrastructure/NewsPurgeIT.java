package io.github.escumartin.neocatecumenal.news.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNewsCommand;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.application.service.DeleteNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.EditNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.GetNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.PurgeExpiredNewsService;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.ActorRole;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import io.github.escumartin.neocatecumenal.news.domain.News;
import io.github.escumartin.neocatecumenal.news.domain.NewsAuthor;
import io.github.escumartin.neocatecumenal.news.domain.NewsBody;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import io.github.escumartin.neocatecumenal.news.domain.NewsNotFound;
import io.github.escumartin.neocatecumenal.news.domain.NewsTitle;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class NewsPurgeIT {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final Actor ADMINISTRATOR = new Actor(ActorRole.ADMINISTRATOR, new CommunityId(UUID.randomUUID()));

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private NewsRepository news;

    @Autowired
    private CommunityDirectory communities;

    @Autowired
    private ScheduledAnnotationBeanPostProcessor scheduler;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.execute("truncate news");
    }

    private static Clock clockAt(String madridLocalDateTime) {
        return Clock.fixed(java.time.LocalDateTime.parse(madridLocalDateTime).atZone(MADRID).toInstant(), MADRID);
    }

    private News publishedAt(Instant at) {
        return news.save(News.publish(new NewsId(UUID.randomUUID()), new NewsAuthor.Parish(),
                new NewsTitle("Secret title"), new NewsBody("Secret body"), at));
    }

    private static Instant oneYearBefore(Clock clock) {
        return ZonedDateTime.now(clock).minusYears(1).toInstant();
    }

    private List<UUID> storedIds() {
        return jdbc.queryForList("select id from news", UUID.class);
    }

    @Test
    void deletesTheNewsPublishedOneYearAndOneSecondAgo() {
        Clock clock = clockAt("2030-05-10T08:00:00");
        News expired = publishedAt(oneYearBefore(clock).minusSeconds(1));

        new PurgeExpiredNewsService(news, clock).purge();

        assertThat(storedIds()).doesNotContain(expired.id().value());
    }

    @Test
    void keepsTheNewsPublishedOneYearMinusOneSecondAgo() {
        Clock clock = clockAt("2030-05-10T08:00:00");
        News recent = publishedAt(oneYearBefore(clock).plusSeconds(1));

        new PurgeExpiredNewsService(news, clock).purge();

        assertThat(storedIds()).containsExactly(recent.id().value());
    }

    @Test
    void keepsTheNewsPublishedExactlyAtTheCutoff() {
        Clock clock = clockAt("2030-05-10T08:00:00");
        News boundary = publishedAt(oneYearBefore(clock));

        new PurgeExpiredNewsService(news, clock).purge();

        assertThat(storedIds()).containsExactly(boundary.id().value());
    }

    @Test
    void aLeapDayNewsIsKeptUntilItsAnniversaryInTheNextYear() {
        News leapDay = publishedAt(ZonedDateTime.of(2028, 2, 29, 12, 0, 0, 0, MADRID).toInstant());

        new PurgeExpiredNewsService(news, clockAt("2029-02-28T12:00:00")).purge();
        assertThat(storedIds()).containsExactly(leapDay.id().value());

        new PurgeExpiredNewsService(news, clockAt("2029-03-01T12:00:00")).purge();
        assertThat(storedIds()).isEmpty();
    }

    @Test
    void theRetentionIsACalendarYearEvenWhenALeapDayIsInBetween() {
        News sameDayLastYear = publishedAt(ZonedDateTime.of(2028, 2, 28, 18, 0, 0, 0, MADRID).toInstant());

        new PurgeExpiredNewsService(news, clockAt("2029-02-28T12:00:00")).purge();

        assertThat(storedIds()).containsExactly(sameDayLastYear.id().value());
    }

    @Test
    void theCutoffFollowsTheMadridDayAcrossTheSummerTimeChange() {
        Clock clock = clockAt("2030-03-31T09:00:00");
        News beforeCutoff = publishedAt(ZonedDateTime.of(2029, 3, 31, 8, 59, 59, 0, MADRID).toInstant());
        News atCutoff = publishedAt(ZonedDateTime.of(2029, 3, 31, 9, 0, 0, 0, MADRID).toInstant());

        new PurgeExpiredNewsService(news, clock).purge();

        assertThat(storedIds()).containsExactly(atCutoff.id().value()).doesNotContain(beforeCutoff.id().value());
    }

    @Test
    void anExpiredNewsItemNotYetPurgedIsNotFoundWhenRead() {
        Clock clock = clockAt("2030-05-10T08:00:00");
        News expired = publishedAt(oneYearBefore(clock).minusSeconds(1));

        assertThatThrownBy(() -> new GetNewsService(news, communities, clock).get(Optional.of(ADMINISTRATOR),
                expired.id())).isInstanceOf(NewsNotFound.class);
    }

    @Test
    void anExpiredNewsItemNotYetPurgedIsNotFoundWhenEdited() {
        Clock clock = clockAt("2030-05-10T08:00:00");
        News expired = publishedAt(oneYearBefore(clock).minusSeconds(1));

        assertThatThrownBy(() -> new EditNewsService(news, communities, clock).edit(ADMINISTRATOR,
                new EditNewsCommand(expired.id(), 0, "Late", "Body"))).isInstanceOf(NewsNotFound.class);
    }

    @Test
    void anExpiredNewsItemNotYetPurgedIsNotFoundWhenDeleted() {
        Clock clock = clockAt("2030-05-10T08:00:00");
        News expired = publishedAt(oneYearBefore(clock).minusSeconds(1));

        assertThatThrownBy(() -> new DeleteNewsService(news, clock).delete(ADMINISTRATOR, expired.id()))
                .isInstanceOf(NewsNotFound.class);
        assertThat(storedIds()).containsExactly(expired.id().value());
    }

    @Test
    void theLogCarriesOnlyTheNumberOfDeletedNews() {
        Clock clock = clockAt("2030-05-10T08:00:00");
        publishedAt(oneYearBefore(clock).minusSeconds(1));
        publishedAt(oneYearBefore(clock).minusSeconds(2));
        publishedAt(oneYearBefore(clock).plusSeconds(1));
        Logger logger = (Logger) LoggerFactory.getLogger(PurgeExpiredNewsService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            new PurgeExpiredNewsService(news, clock).purge();
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getFormattedMessage()).doesNotContain("Secret");
        assertThat(appender.list.getFirst().getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                .containsExactly(org.assertj.core.api.Assertions.tuple("deletedCount", 2));
    }

    @Test
    void thePurgeJobIsScheduledByTheApplication() {
        List<String> scheduled = scheduler.getScheduledTasks().stream()
                .map(task -> task.getTask().getRunnable().toString())
                .toList();

        assertThat(scheduled).anyMatch(runnable -> runnable.contains("NewsPurgeJob"));
    }
}
