package io.github.escumartin.neocatecumenal.groups.infrastructure.in.rest;

import io.github.escumartin.neocatecumenal.generated.api.RandomGroupsApi;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroups;
import io.github.escumartin.neocatecumenal.generated.model.RandomGroupsRequest;
import io.github.escumartin.neocatecumenal.groups.application.port.in.GenerateRandomGroups;
import io.github.escumartin.neocatecumenal.groups.domain.Draw;
import io.github.escumartin.neocatecumenal.groups.domain.GroupCount;
import io.github.escumartin.neocatecumenal.groups.domain.Requester;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class RandomGroupsController implements RandomGroupsApi {

    private final RequesterResolver requesters;
    private final GenerateRandomGroups generateRandomGroups;
    private final MeterRegistry meters;

    RandomGroupsController(RequesterResolver requesters, GenerateRandomGroups generateRandomGroups,
            MeterRegistry meters) {
        this.meters = meters;
        this.requesters = requesters;
        this.generateRandomGroups = generateRandomGroups;
    }

    @Override
    public ResponseEntity<RandomGroups> drawRandomGroups(@Valid RandomGroupsRequest randomGroupsRequest) {
        Requester requester = requesters.currentRequester();
        Draw draw = generateRandomGroups.generate(requester, Optional.ofNullable(randomGroupsRequest.getCommunityId()),
                new GroupCount(randomGroupsRequest.getGroupCount()));
        meters.counter("groups.draw", "result", "ok").increment();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(RandomGroupsMapper.toApi(draw));
    }
}
