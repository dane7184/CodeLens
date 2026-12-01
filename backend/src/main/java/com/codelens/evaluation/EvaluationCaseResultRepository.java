package com.codelens.evaluation;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvaluationCaseResultRepository extends JpaRepository<EvaluationCaseResult, UUID> {

    List<EvaluationCaseResult> findByRunIdOrderBySortOrderAsc(UUID runId);
}
