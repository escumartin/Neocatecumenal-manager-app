package io.github.escumartin.neocatecumenal.news.application.service;

import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteCommunityNews;
import io.github.escumartin.neocatecumenal.news.application.port.out.NewsRepository;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

public class DeleteCommunityNewsService implements DeleteCommunityNews {

    private static final Logger log = LoggerFactory.getLogger(DeleteCommunityNewsService.class);

    private final NewsRepository news;

    public DeleteCommunityNewsService(NewsRepository news) {
        this.news = news;
    }

    @Override
    @Transactional
    public int deleteFor(CommunityId community) {
        int deleted = news.deleteByCommunity(community);
        log.atInfo().addKeyValue("communityId", community.value()).addKeyValue("deletedCount", deleted)
                .log("Noticias de la comunidad borradas");
        return deleted;
    }
}
