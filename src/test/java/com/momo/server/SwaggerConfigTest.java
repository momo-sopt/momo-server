package com.momo.server;

import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("dev")
@MockitoBean(types = ShowtimeRepository.class)
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "spring.flyway.enabled=false"
})
@AutoConfigureMockMvc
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
                .andExpect(jsonPath(operation + ".responses['503']").exists())
                .andExpect(jsonPath(operation + ".responses['500']").exists());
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
}
