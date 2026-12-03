package io.github.escumartin.neocatecumenal.news.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.api.NewsApi;
import io.github.escumartin.neocatecumenal.generated.model.CreateNews;
import io.github.escumartin.neocatecumenal.generated.model.News;
import io.github.escumartin.neocatecumenal.generated.model.NewsAuthorKind;
import io.github.escumartin.neocatecumenal.generated.model.NewsPage;
import io.github.escumartin.neocatecumenal.generated.model.UpdateNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.EditNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.GetNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.ListNews;
import io.github.escumartin.neocatecumenal.news.application.port.in.PublishNews;
import io.github.escumartin.neocatecumenal.news.domain.Actor;
import io.github.escumartin.neocatecumenal.news.domain.NewsForbidden;
import io.github.escumartin.neocatecumenal.news.domain.NewsId;
import java.net.URI;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class NewsController implements NewsApi {

    private final ActorResolver actors;
    private final ListNews listNews;
    private final GetNews getNews;
    private final PublishNews publishNews;
    private final EditNews editNews;
    private final DeleteNews deleteNews;

    NewsController(ActorResolver actors, ListNews listNews, GetNews getNews, PublishNews publishNews,
            EditNews editNews, DeleteNews deleteNews) {
        this.actors = actors;
        this.listNews = listNews;
        this.getNews = getNews;
        this.publishNews = publishNews;
        this.editNews = editNews;
        this.deleteNews = deleteNews;
    }

    @Override
    public ResponseEntity<NewsPage> listNews(NewsAuthorKind authorKind, UUID authorCommunityId, Integer page,
            Integer size) {
        var filter = NewsMapper.toFilter(authorKind, authorCommunityId);
        return ResponseEntity.ok(NewsMapper.toPageResponse(listNews.list(actors.currentActor(), filter, page, size)));
    }

    @Override
    public ResponseEntity<News> getNews(UUID newsId) {
        return ResponseEntity.ok(NewsMapper.toResponse(getNews.get(actors.currentActor(), new NewsId(newsId))));
    }

    @Override
    public ResponseEntity<News> publishNews(CreateNews createNews) {
        var view = publishNews.publish(requireActor(), NewsMapper.toCommand(createNews));
        var response = NewsMapper.toResponse(view);
        return ResponseEntity.created(URI.create("/api/news/" + response.getId())).body(response);
    }

    @Override
    public ResponseEntity<News> updateNews(UUID newsId, UpdateNews updateNews) {
        var view = editNews.edit(requireActor(), NewsMapper.toCommand(newsId, updateNews));
        return ResponseEntity.ok(NewsMapper.toResponse(view));
    }

    @Override
    public ResponseEntity<Void> deleteNews(UUID newsId) {
        deleteNews.delete(requireActor(), new NewsId(newsId));
        return ResponseEntity.noContent().build();
    }

    private Actor requireActor() {
        return actors.currentActor().orElseThrow(NewsForbidden::new);
    }
}
