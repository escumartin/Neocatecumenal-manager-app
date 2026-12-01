package io.github.escumartin.neocatecumenal.groups.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequesterTest {

    @Test
    void aUserIsRequired() {
        assertThatThrownBy(() -> new Requester(null, RequesterRole.MODERATOR, UUID.randomUUID()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void aRoleIsRequired() {
        assertThatThrownBy(() -> new Requester(UUID.randomUUID(), null, UUID.randomUUID()))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void aCommunityIsRequired() {
        assertThatThrownBy(() -> new Requester(UUID.randomUUID(), RequesterRole.REGISTERED, null))
                .isInstanceOf(NullPointerException.class);
    }
}
