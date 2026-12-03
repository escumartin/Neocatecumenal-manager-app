package io.github.escumartin.neocatecumenal.news.infrastructure.in.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.assertj.core.api.Assertions.tuple;

import io.github.escumartin.neocatecumenal.community.CommunityDeleted;
import io.github.escumartin.neocatecumenal.news.application.LogCapture;
import io.github.escumartin.neocatecumenal.news.domain.CommunityId;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;

class CommunityDeletedListenerTest {

    private final List<CommunityId> deleted = new ArrayList<>();
    private final CommunityDeletedListener listener = new CommunityDeletedListener(community -> {
        deleted.add(community);
        return 0;
    });

    @Test
    void aDeletedCommunityHasItsNewsDeleted() {
        UUID community = UUID.randomUUID();

        listener.on(new CommunityDeleted(community));

        assertThat(deleted).containsExactly(new CommunityId(community));
    }

    @Test
    void aFailureInTheDeletionReachesThePublisherSoTheCommunityDeletionIsRolledBack() {
        CommunityDeletedListener failing = new CommunityDeletedListener(community -> {
            throw new IllegalStateException("news deletion failed");
        });

        assertThatThrownBy(() -> failing.on(new CommunityDeleted(UUID.randomUUID())))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aFailureInTheDeletionIsLoggedWithItsCauseAndTheCommunityBeforeBeingRethrown() {
        UUID community = UUID.randomUUID();
        IllegalStateException failure = new IllegalStateException("news deletion failed");
        CommunityDeletedListener failing = new CommunityDeletedListener(id -> {
            throw failure;
        });
        try (LogCapture logs = new LogCapture(CommunityDeletedListener.class)) {
            assertThatThrownBy(() -> failing.on(new CommunityDeleted(community))).isSameAs(failure);

            assertThat(logs.events()).hasSize(1);
            var event = logs.events().getFirst();
            assertThat(event.getLevel().toString()).isEqualTo("ERROR");
            assertThat(event.getFormattedMessage()).isEqualTo("Fallo al borrar noticias de la comunidad");
            assertThat(event.getThrowableProxy().getMessage()).isEqualTo("news deletion failed");
            assertThat(event.getKeyValuePairs()).extracting(pair -> pair.key, pair -> pair.value)
                    .containsExactly(tuple("communityId", community));
        }
    }

    @Test
    void listensSynchronouslyInsideThePublisherTransaction() throws NoSuchMethodException {
        Method method = CommunityDeletedListener.class.getDeclaredMethod("on", CommunityDeleted.class);

        assertThat(method.isAnnotationPresent(EventListener.class)).isTrue();
        assertThat(method.isAnnotationPresent(Async.class)).isFalse();
    }
}
