package io.github.escumartin.neocatecumenal.agenda.infrastructure.out.lock;

import io.github.escumartin.neocatecumenal.agenda.application.port.out.ConvivenceCalendarLock;
import io.github.escumartin.neocatecumenal.agenda.domain.CommunityId;
import jakarta.persistence.EntityManager;
import java.time.YearMonth;
import org.springframework.stereotype.Component;

@Component
public class AdvisoryConvivenceCalendarLock implements ConvivenceCalendarLock {

    private final EntityManager entityManager;

    AdvisoryConvivenceCalendarLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void lock(CommunityId communityId, YearMonth month) {
        entityManager.createNativeQuery("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .setParameter("key", "convivence:" + communityId.value() + ":" + month)
                .getSingleResult();
    }
}
