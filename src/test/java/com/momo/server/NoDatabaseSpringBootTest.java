package com.momo.server;

import com.momo.server.domain.showtime.repository.ShowtimeRepository;
import com.momo.server.domain.showtime.repository.ConcertSyncStatusRepository;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MockitoBean(types = {ShowtimeRepository.class, ConcertSyncStatusRepository.class})
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "spring.flyway.enabled=false"
})
@interface NoDatabaseSpringBootTest {
}
