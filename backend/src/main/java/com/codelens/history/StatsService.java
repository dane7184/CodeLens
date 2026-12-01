package com.codelens.history;

import com.codelens.analysis.AnalysisMapper;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.persistence.AnalysisRepository;
import com.codelens.history.AnalysisStatsResponse.DailyCount;
import com.codelens.history.AnalysisStatsResponse.LanguageCount;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatsService {

    private final AnalysisRepository repository;
    private final Clock clock;

    public StatsService(AnalysisRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * @param days how many days of activity to return, ending today in {@code zone}
     */
    @Transactional(readOnly = true)
    public AnalysisStatsResponse statsFor(UUID userId, int days, ZoneId zone) {
        Map<Severity, Long> severityCounts = AnalysisMapper.emptyCounts();
        for (Object[] row : repository.countIssuesBySeverity(userId)) {
            severityCounts.put((Severity) row[0], (Long) row[1]);
        }
        long totalIssues = severityCounts.values().stream().mapToLong(Long::longValue).sum();

        List<LanguageCount> languages = new ArrayList<>();
        for (Object[] row : repository.countByLanguage(userId)) {
            languages.add(new LanguageCount((Language) row[0], (Long) row[1]));
        }
        languages.sort(Comparator.comparingLong(LanguageCount::count).reversed()
                .thenComparing(LanguageCount::language));

        return new AnalysisStatsResponse(
                repository.countByUserId(userId),
                totalIssues,
                severityCounts.get(Severity.CRITICAL),
                severityCounts.get(Severity.HIGH),
                severityCounts,
                languages,
                activity(userId, days, zone));
    }

    /** One entry per day, including days with no analyses, so the chart has a continuous axis. */
    private List<DailyCount> activity(UUID userId, int days, ZoneId zone) {
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate first = today.minusDays(days - 1L);
        Map<LocalDate, Long> perDay = new TreeMap<>();
        for (LocalDate day = first; !day.isAfter(today); day = day.plusDays(1)) {
            perDay.put(day, 0L);
        }
        Instant from = first.atStartOfDay(zone).toInstant();
        for (Instant createdAt : repository.findCreatedAtSince(userId, from)) {
            perDay.computeIfPresent(createdAt.atZone(zone).toLocalDate(), (day, count) -> count + 1);
        }
        return perDay.entrySet().stream().map(entry -> new DailyCount(entry.getKey(), entry.getValue())).toList();
    }
}
