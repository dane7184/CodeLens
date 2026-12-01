package com.codelens.evaluation;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvaluationDatasetRepository extends JpaRepository<EvaluationDataset, String> {

    List<EvaluationDataset> findAllByOrderBySortOrderAsc();
}
