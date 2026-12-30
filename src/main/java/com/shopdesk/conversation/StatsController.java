package com.shopdesk.conversation;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class StatsController {

    private final StatsService stats;

    StatsController(StatsService stats) {
        this.stats = stats;
    }

    @GetMapping("/api/stats")
    @PreAuthorize("hasRole('OWNER')")
    StatsResponse lastSevenDays() {
        return stats.lastSevenDays();
    }
}
