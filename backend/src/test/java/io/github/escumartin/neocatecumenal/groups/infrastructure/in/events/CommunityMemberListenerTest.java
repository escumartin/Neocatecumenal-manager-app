package io.github.escumartin.neocatecumenal.groups.infrastructure.in.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.escumartin.neocatecumenal.community.MemberDeleted;
import io.github.escumartin.neocatecumenal.community.MemberTransferred;
import io.github.escumartin.neocatecumenal.groups.application.port.in.ForgetMember;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;

class CommunityMemberListenerTest {

    private final List<String> calls = new ArrayList<>();
    private final ForgetMember recording = new ForgetMember() {
        @Override
        public void memberDeleted(UUID memberId, UUID communityId) {
            calls.add("deleted:" + memberId + ":" + communityId);
        }

        @Override
        public void memberTransferred(UUID memberId, UUID fromCommunityId) {
            calls.add("transferred:" + memberId + ":" + fromCommunityId);
        }
    };
    private final CommunityMemberListener listener = new CommunityMemberListener(recording);

    @Test
    void aDeletedMemberIsForgottenInItsCommunity() {
        UUID member = UUID.randomUUID();
        UUID community = UUID.randomUUID();

        listener.on(new MemberDeleted(member, community));

        assertThat(calls).containsExactly("deleted:" + member + ":" + community);
    }

    @Test
    void aTransferredMemberIsForgottenOnlyInTheOriginCommunity() {
        UUID member = UUID.randomUUID();
        UUID origin = UUID.randomUUID();

        listener.on(new MemberTransferred(member, origin, UUID.randomUUID()));

        assertThat(calls).containsExactly("transferred:" + member + ":" + origin);
    }

    @Test
    void aFailureReachesThePublisherSoTheWholeOperationFails() {
        ForgetMember failing = new ForgetMember() {
            @Override
            public void memberDeleted(UUID memberId, UUID communityId) {
                throw new IllegalStateException("database unavailable");
            }

            @Override
            public void memberTransferred(UUID memberId, UUID fromCommunityId) {
                throw new IllegalStateException("database unavailable");
            }
        };

        assertThatThrownBy(() -> new CommunityMemberListener(failing)
                .on(new MemberDeleted(UUID.randomUUID(), UUID.randomUUID()))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new CommunityMemberListener(failing)
                .on(new MemberTransferred(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void listensSynchronouslyWithAPlainEventListener() throws NoSuchMethodException {
        Method deleted = CommunityMemberListener.class.getMethod("on", MemberDeleted.class);
        Method transferred = CommunityMemberListener.class.getMethod("on", MemberTransferred.class);

        assertThat(deleted.isAnnotationPresent(EventListener.class)).isTrue();
        assertThat(transferred.isAnnotationPresent(EventListener.class)).isTrue();
        assertThat(deleted.isAnnotationPresent(Async.class)).isFalse();
        assertThat(transferred.isAnnotationPresent(Async.class)).isFalse();
    }
}
