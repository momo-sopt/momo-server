package com.momo.server.infrastructure.kopis;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public record KopisConcert(
        String id,
        String title,
        String venue,
        String posterUrl,
        List<Instant> starts,
        Duration runtime
) {
}
