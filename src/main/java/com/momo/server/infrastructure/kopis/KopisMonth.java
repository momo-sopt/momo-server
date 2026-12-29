package com.momo.server.infrastructure.kopis;

import java.util.List;
import java.util.Map;

public record KopisMonth(List<KopisConcert> concerts, Map<String, Integer> excludedByReason) {

    public int excludedCount() {
        return excludedByReason.values().stream().mapToInt(Integer::intValue).sum();
    }
}
