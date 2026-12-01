package io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.api.RandomGroupsApi;
import io.github.escumartin.neocatecumenal.generated.model.MarkRandomGroupsUsedRequest;
import io.github.escumartin.neocatecumenal.generated.model.MemberUsedRandomGroups;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroups;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroupsRequest;
import io.github.escumartin.neocatecumenal.generated.model.UsedRandomGroups;
import io.github.escumartin.neocatecumenal.groups.application.port.in.DeleteUsedDraw;
import io.github.escumartin.neocatecumenal.groups.application.port.in.GenerateRandomGroups;
import io.github.escumartin.neocatecumenal.groups.application.port.in.ListMemberUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.ListUsedDraws;
import io.github.escumartin.neocatecumenal.groups.application.port.in.GeneratedDraw;
import io.github.escumartin.neocatecumenal.groups.application.port.in.MarkDrawUsed;
import io.github.escumartin.neocatecumenal.groups.application.port.in.MarkResult;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.github.escumartin.neocatecumenal.groups.domain.SplitMode;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class RandomGroupsController implements RandomGroupsApi {

    private static final String USED_DRAWS_PATH = "/api/random-groups/used/";

    private final RequesterResolver requesters;
    private final GenerateRandomGroups generateRandomGroups;
    private final MarkDrawUsed markDrawUsed;
    private final ListUsedDraws listUsedDraws;
    private final DeleteUsedDraw deleteUsedDraw;
    private final ListMemberUsedDraws listMemberUsedDraws;
    private final MeterRegistry meters;

    RandomGroupsController(RequesterResolver requesters, GenerateRandomGroups generateRandomGroups,
            MarkDrawUsed markDrawUsed, ListUsedDraws listUsedDraws, DeleteUsedDraw deleteUsedDraw,
            ListMemberUsedDraws listMemberUsedDraws, MeterRegistry meters) {
        this.meters = meters;
        this.requesters = requesters;
        this.generateRandomGroups = generateRandomGroups;
        this.markDrawUsed = markDrawUsed;
        this.listUsedDraws = listUsedDraws;
        this.deleteUsedDraw = deleteUsedDraw;
        this.listMemberUsedDraws = listMemberUsedDraws;
    }

    @Override
    public ResponseEntity<RandomGroups> drawRandomGroups(@Valid RandomGroupsRequest randomGroupsRequest) {
        Requester requester = requesters.currentRequester();
        SplitMode mode = Boolean.FALSE.equals(randomGroupsRequest.getKeepCouplesTogether())
                ? SplitMode.SEPARATE_COUPLES : SplitMode.KEEP_COUPLES;
        GeneratedDraw generated = generateRandomGroups.generate(requester,
                Optional.ofNullable(randomGroupsRequest.getCommunityId()),
                new GroupCount(randomGroupsRequest.getGroupCount()), mode);
        meters.counter("groups.draw", "result", "ok").increment();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(RandomGroupsMapper.toApi(generated));
    }

    @Override
    public ResponseEntity<UsedRandomGroups> markRandomGroupsUsed(
            @Valid MarkRandomGroupsUsedRequest markRandomGroupsUsedRequest) {
        MarkResult result = markDrawUsed.mark(requesters.currentRequester(),
                markRandomGroupsUsedRequest.getDrawToken());
        UsedRandomGroups body = RandomGroupsMapper.toApi(result.draw());
        ResponseEntity.BodyBuilder response = result.created()
                ? ResponseEntity.created(URI.create(USED_DRAWS_PATH + result.draw().id()))
                : ResponseEntity.ok();
        return response.cacheControl(CacheControl.noStore()).body(body);
    }

    @Override
    public ResponseEntity<List<UsedRandomGroups>> listUsedRandomGroups(UUID communityId) {
        List<UsedRandomGroups> body = listUsedDraws
                .list(requesters.currentRequester(), Optional.ofNullable(communityId)).stream()
                .map(RandomGroupsMapper::toApi).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @Override
    public ResponseEntity<Void> deleteUsedRandomGroups(UUID usedDrawId) {
        deleteUsedDraw.delete(requesters.currentRequester(), usedDrawId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<List<MemberUsedRandomGroups>> exportMemberUsedRandomGroups(UUID memberId) {
        List<MemberUsedRandomGroups> body = listMemberUsedDraws.list(requesters.currentRequester(), memberId)
                .stream().map(RandomGroupsMapper::toApi).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
