package io.github.escumartin.neocatecumenal.community;

import java.util.UUID;

public record MemberTransferred(UUID memberId, UUID fromCommunityId, UUID toCommunityId) {
}
