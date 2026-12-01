package com.codelens.history;

import com.codelens.analysis.dto.AnalysisSummaryResponse;
import com.codelens.analysis.model.Language;
import com.codelens.auth.AuthenticatedUser;
import com.codelens.common.api.ApiResponse;
import com.codelens.common.api.PageResponse;
import com.codelens.common.error.ApiException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Listing, search and statistics over the signed-in user's saved analyses. */
@RestController
@RequestMapping("/api/v1/analyses")
public class HistoryController {

    private static final int MAX_STATS_DAYS = 90;

    private final HistoryService historyService;
    private final StatsService statsService;

    public HistoryController(HistoryService historyService, StatsService statsService) {
        this.historyService = historyService;
        this.statsService = statsService;
    }

    @GetMapping
    public ApiResponse<PageResponse<AnalysisSummaryResponse>> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Language language,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String tz,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "The start date must not be after the end date.");
        }
        HistoryQuery query = new HistoryQuery(q, language, from, to, zone(tz), page, size);
        return ApiResponse.ok(historyService.search(user.id(), query));
    }

    @GetMapping("/stats")
    public ApiResponse<AnalysisStatsResponse> stats(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "30") int days,
            @RequestParam(required = false) String tz) {
        int boundedDays = Math.min(Math.max(days, 1), MAX_STATS_DAYS);
        return ApiResponse.ok(statsService.statsFor(user.id(), boundedDays, zone(tz)));
    }

    /** The browser's time zone decides where one day ends and the next begins. */
    private static ZoneId zone(String tz) {
        if (tz == null || tz.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(tz);
        } catch (DateTimeException ex) {
            throw ApiException.badRequest("INVALID_TIME_ZONE", "The time zone is not recognized.");
        }
    }
}
