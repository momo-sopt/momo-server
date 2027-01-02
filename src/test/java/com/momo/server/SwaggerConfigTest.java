package com.momo.server;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("dev")
@NoDatabaseSpringBootTest
@AutoConfigureMockMvc
@Import(SwaggerTestController.class)
class SwaggerConfigTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void documentsPublicMonthlyConcertQuery() throws Exception {
        String operation = "$.paths['/v1/concerts'].get";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".security").doesNotExist())
                .andExpect(jsonPath(operation + ".parameters.length()").value(1))
                .andExpect(jsonPath(operation + ".parameters[0].name").value("yearMonth"))
                .andExpect(jsonPath(operation + ".parameters[0].in").value("query"))
                .andExpect(jsonPath(operation + ".parameters[0].required").value(true))
                .andExpect(jsonPath(operation + ".responses['200'].content['application/json'].schema").exists())
                .andExpect(jsonPath(operation + ".responses['400'].content['application/json'].examples.length()").value(2))
                .andExpect(jsonPath(operation + ".responses['503'].content['application/json'].examples.default.value.code")
                        .value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath(operation + ".responses['503'].content['application/json'].examples.SYNC_NOT_STARTED.value.status").value(503))
                .andExpect(jsonPath(operation + ".responses['503'].content['application/json'].examples.SYNC_IN_PROGRESS.value.status").value(503))
                .andExpect(jsonPath(operation + ".responses['503'].content['application/json'].examples.SYNC_FAILED.value.status").value(503))
                .andExpect(jsonPath(operation + ".responses['500'].content['application/json'].example.code")
                        .value("INTERNAL_SERVER_ERROR"));
    }

    @Test
    void documentsPublicPartyList() throws Exception {
        String operation = "$.paths['/v1/parties'].get";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(operation + ".parameters.length()").value(4))
                .andExpect(jsonPath(operation + ".responses['200'].content['application/json'].schema").exists())
                .andExpect(jsonPath(operation + ".responses['400'].content['application/json'].examples.INVALID_INPUT.value.code").value("INVALID_INPUT"))
                .andExpect(jsonPath(operation + ".responses['400'].content['application/json'].examples.INVALID_PAGE.value.code").value("INVALID_PAGE"))
                .andExpect(jsonPath(operation + ".responses['400'].content['application/json'].examples.INVALID_PAGE.value.message").value("page는 1 이상의 정수여야 하며 조회 범위를 초과할 수 없습니다."))
                .andExpect(jsonPath(operation + ".responses['400'].content['application/json'].examples.INVALID_PAGE_SIZE.value.code").value("INVALID_PAGE_SIZE"))
                .andExpect(jsonPath(operation + ".responses['400'].content['application/json'].examples.INVALID_PAGE_SIZE.value.message").value("size는 1~100 사이의 정수여야 합니다."))
                .andExpect(jsonPath(operation + ".responses['401'].content['application/json'].examples.UNAUTHORIZED.value.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath(operation + ".responses['404'].content['application/json'].examples.SHOWTIME_NOT_FOUND.value.code").value("SHOWTIME_NOT_FOUND"));
    }

    @ParameterizedTest
    @CsvSource({
            "MISSING_YEAR_MONTH, /v1/concerts",
            "INVALID_YEAR_MONTH, /v1/concerts?yearMonth=202701"
    })
    void documentsYearMonthErrorsAsReturned(String code, String url, @Autowired ObjectMapper mapper) throws Exception {
        var docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse();
        var examples = mapper.readTree(docs.getContentAsByteArray())
                .at("/paths/~1v1~1concerts/get/responses/400/content/application~1json/examples");

        var actual = mvc.perform(get(url))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code))
                .andReturn().getResponse();
        assertThat(examples.path(code).path("value")).isEqualTo(mapper.readTree(actual.getContentAsByteArray()));
    }

    @Test
    void exposesMomoApiDocsWithOptionalBearerAuth() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("MOMO API"))
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.security").doesNotExist());
    }

    @Test
    void documentsInterfaceExceptionsByStatusAndMatchesActualError(@Autowired ObjectMapper mapper) throws Exception {
        String responses = "$.paths['/test/pages'].get.responses";
        String badRequest = responses + "['400'].content['application/json']";
        String serverError = responses + "['500'].content['application/json']";
        var docs = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(responses + "['200'].description").value("조회 성공"))
                .andExpect(jsonPath(badRequest + ".schema.properties.code").exists())
                .andExpect(jsonPath(badRequest + ".examples.length()").value(2))
                .andExpect(jsonPath(badRequest + ".examples.INVALID_PAGE_SIZE.value.code").value("INVALID_PAGE_SIZE"))
                .andExpect(jsonPath(responses + "['500'].description").value("서버 오류"))
                .andExpect(jsonPath(serverError + ".example").doesNotHaveJsonPath())
                .andExpect(jsonPath(serverError + ".examples.default.value.message").value("기존 예시"))
                .andExpect(jsonPath(serverError + ".examples.INTERNAL_SERVER_ERROR.value.status").value(500))
                .andReturn().getResponse();

        var actual = mvc.perform(get("/test/pages")).andExpect(status().isBadRequest()).andReturn().getResponse();
        var example = mapper.readTree(docs.getContentAsByteArray()).at(
                "/paths/~1test~1pages/get/responses/400/content/application~1json/examples/INVALID_PAGE/value");
        assertThat(example).isEqualTo(mapper.readTree(actual.getContentAsByteArray()));
    }

    @Test
    void keepsExplicitExampleWhenItsNameMatchesTheErrorCode() throws Exception {
        String examples = "$.paths['/test/explicit'].get.responses['400'].content['application/json'].examples";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(examples + ".INVALID_PAGE.value.message").value("직접 작성한 예시"))
                .andExpect(jsonPath(examples + ".INVALID_PAGE_SIZE.value.status").value(400));
    }

    @Test
    void documentsInvalidNicknameAsBadRequest(@Autowired ObjectMapper mapper) throws Exception {
        var actual = mvc.perform(get("/test/nickname").param("nickname", "민지 "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("INVALID_NICKNAME"))
                .andReturn().getResponse();
        var docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse();
        var example = mapper.readTree(docs.getContentAsByteArray())
                .at("/paths/~1test~1nickname/get/responses/400/content/application~1json/examples/INVALID_NICKNAME/value");
        assertThat(example).isEqualTo(mapper.readTree(actual.getContentAsByteArray()));
    }
}
