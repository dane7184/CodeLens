package com.codelens.evaluation;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EvaluationRunRepository extends JpaRepository<EvaluationRun, UUID> {

    Page<EvaluationRun> findAllByOrderByCreatedAtDesc(Pageable pageable);

    boolean existsByStatus(EvaluationRun.Status status);

    @Modifying
    @Query("""
            update EvaluationRun r set r.status = :failed, r.errorMessage = :message, r.completedAt = :now
            where r.status = :running
            """)
    int failRunning(
            @Param("running") EvaluationRun.Status running,
            @Param("failed") EvaluationRun.Status failed,
            @Param("message") String message,
            @Param("now") Instant now);
}
