package io.github.escumartin.neocatecumenal.news.infrastructure.config;

import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteCommunityNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.GetNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.ListNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.PurgeExpiredNews;
import io.github.escumartin.neocatecumenal.news.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.application.service.DeleteCommunityNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.DeleteNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.EditNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.GetNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.ListNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.PublishNewsService;
import io.github.escumartin.neocatecumenal.news.application.service.PurgeExpiredNewsService;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NewsConfig {

    @Bean
    NewsServiceClock newsServiceClock(Clock clock) {
        return new NewsServiceClock(clock.withZone(ZoneId.of("Europe/Madrid")));
    }

    @Bean
    ListNews listNews(NewsRepository news, CommunityDirectory communities, NewsServiceClock clock) {
        return new ListNewsService(news, communities, clock.clock());
    }

    @Bean
    GetNews getNews(NewsRepository news, CommunityDirectory communities, NewsServiceClock clock) {
        return new GetNewsService(news, communities, clock.clock());
    }

    @Bean
    PublishNews publishNews(NewsRepository news, CommunityDirectory communities, NewsServiceClock clock) {
        return new PublishNewsService(news, communities, clock.clock());
    }

    @Bean
    EditNews editNews(NewsRepository news, CommunityDirectory communities, NewsServiceClock clock) {
        return new EditNewsService(news, communities, clock.clock());
    }

    @Bean
    DeleteNews deleteNews(NewsRepository news, NewsServiceClock clock) {
        return new DeleteNewsService(news, clock.clock());
    }

    @Bean
    DeleteCommunityNews deleteCommunityNews(NewsRepository news) {
        return new DeleteCommunityNewsService(news);
    }

    @Bean
    PurgeExpiredNews purgeExpiredNews(NewsRepository news, NewsServiceClock clock) {
        return new PurgeExpiredNewsService(news, clock.clock());
    }
}
