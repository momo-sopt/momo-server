package com.momo.server;

import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ActiveProfiles("test")
@MockitoBean(types = ShowtimeRepository.class)
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "spring.flyway.enabled=false"
})
class MomoServerApplicationTests {

    @Test
    void contextLoads() {
    }

}
