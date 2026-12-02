package io.github.escumartin.neocatecumenal.agenda.infrastructure;

import com.jayway.jsonpath.JsonPath;
import org.springframework.test.web.servlet.ResultActions;

final class JsonPathReader {

    private JsonPathReader() {
    }

    static String id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }
}
