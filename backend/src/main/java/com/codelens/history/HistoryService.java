package com.codelens.history;

import com.codelens.analysis.AnalysisMapper;
import com.codelens.analysis.dto.AnalysisSummaryResponse;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.persistence.Analysis;
import com.codelens.analysis.persistence.AnalysisRepository;
import com.codelens.common.api.PageResponse;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HistoryService {

    private static final int MAX_PAGE_SIZE = 50;

    private final AnalysisRepository repository;
    private final AnalysisMapper mapper;

    public HistoryService(AnalysisRepository repository, AnalysisMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<AnalysisSummaryResponse> search(UUID userId, HistoryQuery query) {
        PageRequest pageRequest = PageRequest.of(
                Math.max(0, query.page()),
                Math.min(Math.max(1, query.size()), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Analysis> page = repository.findAll(specification(userId, query), pageRequest);
        Map<UUID, Map<Severity, Long>> counts = severityCounts(page.getContent());
        return PageResponse.from(page, analysis -> mapper.toSummary(analysis, counts.get(analysis.getId())));
    }

    /** The user id is always the first predicate, so a query can only ever see its owner's rows. */
    private static Specification<Analysis> specification(UUID userId, HistoryQuery query) {
        return (root, criteria, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.equal(root.get("userId"), userId));

            if (query.language() != null) {
                predicates.add(builder.equal(root.get("language"), query.language()));
            }
            if (query.from() != null) {
                predicates.add(builder.greaterThanOrEqualTo(
                        root.get("createdAt"), query.from().atStartOfDay(query.zone()).toInstant()));
            }
            if (query.to() != null) {
                predicates.add(builder.lessThan(
                        root.get("createdAt"), query.to().plusDays(1).atStartOfDay(query.zone()).toInstant()));
            }
            if (query.text() != null && !query.text().isBlank()) {
                String pattern = "%" + escapeLike(query.text().strip().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("title")), pattern, '\\'),
                        builder.like(builder.lower(root.get("sourceCode")), pattern, '\\')));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<UUID, Map<Severity, Long>> severityCounts(List<Analysis> analyses) {
        Map<UUID, Map<Severity, Long>> counts = new HashMap<>();
        if (analyses.isEmpty()) {
            return counts;
        }
        List<UUID> ids = analyses.stream().map(Analysis::getId).toList();
        for (Object[] row : repository.countIssuesBySeverityFor(ids)) {
            counts.computeIfAbsent((UUID) row[0], ignored -> AnalysisMapper.emptyCounts())
                    .put((Severity) row[1], (Long) row[2]);
        }
        return counts;
    }

    /** Makes %, _ and \ in the search text match literally. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
