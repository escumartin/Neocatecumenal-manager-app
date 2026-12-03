package io.github.escumartin.neocatecumenal.news.infrastructure.in.events;

import io.github.escumartin.neocatecumenal.community.CommunityDeleted;
import io.github.escumartin.neocatecumenal.news.application.port.in.DeleteCommunityNews;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component("newsCommunityDeletedListener")
public class CommunityDeletedListener {

    private static final Logger log = LoggerFactory.getLogger(CommunityDeletedListener.class);

    private final DeleteCommunityNews deleteCommunityNews;

    public CommunityDeletedListener(DeleteCommunityNews deleteCommunityNews) {
        this.deleteCommunityNews = deleteCommunityNews;
    }

    @EventListener
    public void on(CommunityDeleted event) {
        try {
            deleteCommunityNews.deleteFor(new CommunityId(event.communityId()));
        } catch (RuntimeException failure) {
            log.atError().setCause(failure).addKeyValue("communityId", event.communityId())
                    .log("Fallo al borrar noticias de la comunidad");
            throw failure;
        }
    }
}
