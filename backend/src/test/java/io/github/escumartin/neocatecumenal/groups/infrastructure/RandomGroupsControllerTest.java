package io.github.escumartin.neocatecumenal.groups.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionRepository;
import io.github.escumartin.neocatecumenal.identity.application.port.out.SessionTokenIssuer;
import io.github.escumartin.neocatecumenal.identity.application.port.out.UserRepository;
import io.github.escumartin.neocatecumenal.identity.domain.UserRole;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RandomGroupsControllerTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @Autowired
    private SessionRepository sessions;

    @Autowired
    private SessionTokenIssuer tokens;

    @Autowired
    private MeterRegistry meters;

    private GroupsApiFixture fixture;
    private UUID home;
    private String registered;

    @BeforeEach
    void setUp() {
        fixture = new GroupsApiFixture(jdbc, users, sessions, tokens);
        fixture.reset();
        home = fixture.community(1);
        registered = fixture.bearer(UserRole.REGISTERED, home);
    }

    private ResultActions draw(String body) throws Exception {
        return mockMvc.perform(post("/api/random-groups").header(HttpHeaders.AUTHORIZATION, registered)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void membersInHome(int size) {
        for (int index = 0; index < size; index++) {
            fixture.member(home, "Given" + index, index % 2 == 0 ? "Family" + index : null);
        }
    }

    @Test
    void aRegisteredUserGetsTheRequestedNumberOfGroupsWithNoStoreCaching() throws Exception {
        membersInHome(23);

        draw("{\"groupCount\":5}")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.groups", hasSize(5)))
                .andExpect(jsonPath("$.groups[0].number").value(1))
                .andExpect(jsonPath("$.groups[4].number").value(5));
    }

    @Test
    void aSuccessfulDrawIsCountedWithOnlyTheOkResult() throws Exception {
        membersInHome(4);
        double before = meters.counter("groups.draw", "result", "ok").count();

        draw("{\"groupCount\":2}").andExpect(status().isOk());

        assertThat(meters.get("groups.draw").tag("result", "ok").counter().count()).isEqualTo(before + 1);
        assertThat(meters.get("groups.draw").counters()).allSatisfy(counter -> assertThat(counter.getId().getTags())
                .extracting(tag -> tag.getKey()).containsExactly("result"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"groupCount\":1}", "{\"groupCount\":21}"})
    void everyRejectedGroupCountIsCountedAsValidationFailed(String body) throws Exception {
        double before = meters.counter("groups.draw", "result", "VALIDATION_FAILED").count();

        draw(body).andExpect(status().isUnprocessableContent());

        assertThat(meters.get("groups.draw").tag("result", "VALIDATION_FAILED").counter().count())
                .isEqualTo(before + 1);
    }

    @Test
    void groupSizesDifferByAtMostOneAndEveryMemberAppearsOnce() throws Exception {
        membersInHome(23);

        String body = draw("{\"groupCount\":5}").andReturn().getResponse().getContentAsString();

        assertThat(
                JsonPath.<List<Integer>>read(body, "$.groups[*].members.length()"))
                .containsExactlyInAnyOrder(5, 5, 5, 4, 4);
        assertThat(
                JsonPath.<List<String>>read(body, "$.groups[*].members[*].givenName"))
                .doesNotHaveDuplicates().hasSize(23);
    }

    @Test
    void eachMemberCarriesOnlyTheGivenNameAndTheSurnamesWhenTheyExist() throws Exception {
        fixture.member(home, "Ana", "Pérez");
        fixture.member(home, "Luis", null);

        draw("{\"groupCount\":2}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups[*].members[?(@.givenName == 'Ana')].surnames").value("Pérez"))
                .andExpect(jsonPath("$.groups[*].members[?(@.givenName == 'Ana')].mobile").isEmpty())
                .andExpect(jsonPath("$.groups[*].members[?(@.givenName == 'Ana')].email").isEmpty())
                .andExpect(jsonPath("$.groups[*].members[?(@.givenName == 'Ana')].id").isEmpty())
                .andExpect(jsonPath("$.groups[*].members[?(@.givenName == 'Luis')].surnames").isEmpty());
    }

    @Test
    void aCommunityWithoutMembersGetsEmptyGroups() throws Exception {
        draw("{\"groupCount\":3}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups", hasSize(3)))
                .andExpect(jsonPath("$.groups[0].members", hasSize(0)))
                .andExpect(jsonPath("$.groups[2].members", hasSize(0)));
    }

    @Test
    void twoConsecutiveCallsEachReturnACompleteValidSplit() throws Exception {
        membersInHome(10);

        for (int call = 0; call < 2; call++) {
            String body = draw("{\"groupCount\":4}").andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString();
            assertThat(
                    JsonPath.<List<Integer>>read(body, "$.groups[*].members.length()"))
                    .containsExactlyInAnyOrder(3, 3, 2, 2);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 21, 0, -3})
    void aGroupCountOutOfRangeIsRejectedWithoutAnyGroup(int groupCount) throws Exception {
        membersInHome(5);

        draw("{\"groupCount\":" + groupCount + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("groupCount"))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_FORMAT"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    @Test
    void aMissingGroupCountIsRequired() throws Exception {
        draw("{}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("groupCount"))
                .andExpect(jsonPath("$.errors[0].code").value("REQUIRED"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"groupCount\":2.5}", "{\"groupCount\":\"5\"}", "{\"groupCount\":true}", "not json"})
    void aNonIntegerGroupCountIsAnInvalidBody(String body) throws Exception {
        draw(body)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("body"))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_FORMAT"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    private UUID marriedPair(String firstName, String secondName) {
        UUID first = fixture.member(home, firstName, "Pérez");
        UUID second = fixture.member(home, secondName, "Gómez");
        fixture.marry(first, second);
        return first;
    }

    private static String membersOf(String body, int group) {
        return JsonPath.<List<String>>read(body, "$.groups[" + group + "].members[*].givenName").toString();
    }

    @Test
    void aMissingKeepCouplesTogetherKeepsTheMarriagesTogether() throws Exception {
        marriedPair("Ana", "Luis");
        marriedPair("Eva", "Pepe");
        membersInHome(4);

        for (int attempt = 0; attempt < 10; attempt++) {
            String body = draw("{\"groupCount\":2}").andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString();

            for (int group = 0; group < 2; group++) {
                String names = membersOf(body, group);
                assertThat(names.contains("Ana")).isEqualTo(names.contains("Luis"));
                assertThat(names.contains("Eva")).isEqualTo(names.contains("Pepe"));
            }
        }
    }

    @Test
    void anExplicitKeepCouplesTogetherTrueBehavesTheSame() throws Exception {
        marriedPair("Ana", "Luis");
        membersInHome(2);

        String body = draw("{\"groupCount\":2,\"keepCouplesTogether\":true}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        for (int group = 0; group < 2; group++) {
            String names = membersOf(body, group);
            assertThat(names.contains("Ana")).isEqualTo(names.contains("Luis"));
        }
    }

    @Test
    void anExplicitKeepCouplesTogetherFalseSeparatesTheSpousesAndOmitsUnevenSizes() throws Exception {
        marriedPair("Ana", "Luis");
        marriedPair("Eva", "Pepe");
        marriedPair("Mar", "Juan");

        for (int attempt = 0; attempt < 10; attempt++) {
            String body = draw("{\"groupCount\":2,\"keepCouplesTogether\":false}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.unevenSizes").doesNotExist())
                    .andExpect(jsonPath("$.groups[0].members", hasSize(3)))
                    .andExpect(jsonPath("$.groups[1].members", hasSize(3)))
                    .andExpect(jsonPath("$.groups[*].members[?(@.marriedWithNext == true)]").isEmpty())
                    .andReturn().getResponse().getContentAsString();

            for (int group = 0; group < 2; group++) {
                String names = membersOf(body, group);
                assertThat(names.contains("Ana")).isNotEqualTo(names.contains("Luis"));
                assertThat(names.contains("Eva")).isNotEqualTo(names.contains("Pepe"));
                assertThat(names.contains("Mar")).isNotEqualTo(names.contains("Juan"));
            }
        }
    }

    @Test
    void aSingleMarriageInTwoGroupsPutsOneSpouseInEachGroupWhenSeparated() throws Exception {
        marriedPair("Ana", "Luis");

        draw("{\"groupCount\":2,\"keepCouplesTogether\":false}").andExpect(status().isOk())
                .andExpect(jsonPath("$.unevenSizes").doesNotExist())
                .andExpect(jsonPath("$.groups[0].members", hasSize(1)))
                .andExpect(jsonPath("$.groups[1].members", hasSize(1)));
    }

    @Test
    void theFirstSpouseOfEachCoupleSharingAGroupCarriesMarriedWithNext() throws Exception {
        marriedPair("Ana", "Luis");
        fixture.member(home, "Zoe", null);
        fixture.member(home, "Hugo", null);

        String body = draw("{\"groupCount\":2}").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        int coupleGroup = membersOf(body, 0).contains("Ana") ? 0 : 1;
        List<String> names = JsonPath.read(body, "$.groups[" + coupleGroup + "].members[*].givenName");
        int ana = names.indexOf("Ana");
        int luis = names.indexOf("Luis");
        assertThat(Math.abs(ana - luis)).isEqualTo(1);
        assertThat(JsonPath.<List<String>>read(body, "$.groups[*].members[?(@.marriedWithNext == true)].givenName"))
                .containsExactly(names.get(Math.min(ana, luis)));
    }

    @Test
    void unevenSizesAppearsOnlyWhenTheSizesDifferByTwo() throws Exception {
        marriedPair("Ana", "Luis");

        draw("{\"groupCount\":2}").andExpect(status().isOk()).andExpect(jsonPath("$.unevenSizes").value(true));

        fixture.member(home, "Zoe", null);
        fixture.member(home, "Hugo", null);

        draw("{\"groupCount\":2}").andExpect(status().isOk()).andExpect(jsonPath("$.unevenSizes").doesNotExist());
    }

    @Test
    void marriedMembersCarryNoOtherDataThanTheNamesAndTheMarriageFlag() throws Exception {
        marriedPair("Ana", "Luis");

        draw("{\"groupCount\":2}")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.groups[*].members[*].id").isEmpty())
                .andExpect(jsonPath("$.groups[*].members[*].spouse").isEmpty())
                .andExpect(jsonPath("$.groups[*].members[*].spouseId").isEmpty())
                .andExpect(jsonPath("$.groups[*].members[*].mobile").isEmpty())
                .andExpect(jsonPath("$.groups[*].members[*].email").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"yes\"", "{}", "[]"})
    void aNonBooleanKeepCouplesTogetherIsAnInvalidBody(String value) throws Exception {
        membersInHome(3);

        draw("{\"groupCount\":2,\"keepCouplesTogether\":" + value + "}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("body"))
                .andExpect(jsonPath("$.errors[0].code").value("INVALID_FORMAT"))
                .andExpect(jsonPath("$.groups").doesNotExist());
    }

    @Test
    void theCapturedLogNeverCarriesMemberNames() throws Exception {
        ch.qos.logback.classic.Logger root = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory
                .getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender =
                new ch.qos.logback.core.read.ListAppender<>();
        appender.start();
        root.addAppender(appender);
        try {
            marriedPair("Ana", "Luis");
            membersInHome(3);

            draw("{\"groupCount\":2}").andExpect(status().isOk());
            draw("{\"groupCount\":2,\"keepCouplesTogether\":\"yes\"}").andExpect(status().isUnprocessableContent());

            assertThat(appender.list).extracting(event -> event.getFormattedMessage() + event.getKeyValuePairs())
                    .noneMatch(line -> line.contains("Ana") || line.contains("Luis") || line.contains("Pérez")
                            || line.contains("Gómez"));
        } finally {
            root.detachAppender(appender);
        }
    }
}
