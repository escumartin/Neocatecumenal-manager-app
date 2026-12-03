package io.github.escumartin.neocatecumenal.community.infrastructure.config;

import io.github.escumartin.neocatecumenal.community.CommunityDeleted;
import io.github.escumartin.neocatecumenal.community.MemberDeleted;
import io.github.escumartin.neocatecumenal.community.MemberTransferred;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityEvents;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
class SpringCommunityEvents implements CommunityEvents {

    private final ApplicationEventPublisher publisher;

    SpringCommunityEvents(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(MemberDeleted event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(MemberTransferred event) {
        publisher.publishEvent(event);
    }

    @Override
    public void publish(CommunityDeleted event) {
        publisher.publishEvent(event);
    }
}
