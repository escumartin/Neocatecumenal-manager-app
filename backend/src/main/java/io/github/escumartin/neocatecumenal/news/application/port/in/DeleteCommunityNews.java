package io.github.escumartin.neocatecumenal.news.application.port.in;

import io.github.escumartin.neocatecumenal.news.domain.CommunityId;

public interface DeleteCommunityNews {

    int deleteFor(CommunityId community);
}
