package io.github.escumartin.neocatecumenal.community.application;

import io.github.escumartin.neocatecumenal.community.CommunityDeleted;
import io.github.escumartin.neocatecumenal.community.MemberDeleted;
import io.github.escumartin.neocatecumenal.community.MemberTransferred;
import io.github.escumartin.neocatecumenal.community.application.port.out.CommunityEvents;
import java.util.ArrayList;
import java.util.List;

final class RecordingCommunityEvents implements CommunityEvents {

    final List<Object> published = new ArrayList<>();
    List<String> log = new ArrayList<>();
    RuntimeException failure;

    @Override
    public void publish(MemberDeleted event) {
        record(event);
    }

    @Override
    public void publish(MemberTransferred event) {
        record(event);
    }

    @Override
    public void publish(CommunityDeleted event) {
        record(event);
    }

    private void record(Object event) {
        log.add("event");
        published.add(event);
        if (failure != null) {
            throw failure;
        }
    }
}
