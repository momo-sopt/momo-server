package com.momo.server;

import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("prod")
@MockitoBean(types = ShowtimeRepository.class)
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "spring.flyway.enabled=false"
})
@AutoConfigureMockMvc
class ProductionSwaggerTest {

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {
            "/swagger-ui.html", "/swagger-ui/index.html", "/webjars/swagger-ui/index.html",
            "/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config"
    })
    void doesNotExposeApiDocumentation(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }
}
