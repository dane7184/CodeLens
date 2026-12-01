package com.codelens.analysis.persistence;

import com.codelens.analysis.model.AnalysisStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every query that reads or deletes a user's analysis takes the user id, so
 * ownership is enforced by the database query itself.
 */
public interface AnalysisRepository extends JpaRepository<Analysis, UUID>, JpaSpecificationExecutor<Analysis> {

    Optional<Analysis> findByIdAndUserId(UUID id, UUID userId);

    long countByUserId(UUID userId);

    @Modifying
    @Query("delete from Analysis a where a.id = :id and a.userId = :userId")
    int deleteOwned(@Param("id") UUID id, @Param("userId") UUID userId);

    @Query("select a.language, count(a) from Analysis a where a.userId = :userId group by a.language")
    List<Object[]> countByLanguage(@Param("userId") UUID userId);

    @Query("select a.createdAt from Analysis a where a.userId = :userId and a.createdAt >= :from")
    List<Instant> findCreatedAtSince(@Param("userId") UUID userId, @Param("from") Instant from);

    @Query("""
            select i.severity, count(i) from AnalysisIssue i
            where i.analysis.userId = :userId
            group by i.severity
            """)
    List<Object[]> countIssuesBySeverity(@Param("userId") UUID userId);

    @Query("""
            select i.analysis.id, i.severity, count(i) from AnalysisIssue i
            where i.analysis.id in :analysisIds
            group by i.analysis.id, i.severity
            """)
    List<Object[]> countIssuesBySeverityFor(@Param("analysisIds") Collection<UUID> analysisIds);

    @Modifying
    @Query("""
            update Analysis a set a.status = :failed, a.errorMessage = :message, a.completedAt = :now
            where a.status in :unfinished
            """)
    int failUnfinished(
            @Param("unfinished") Collection<AnalysisStatus> unfinished,
            @Param("failed") AnalysisStatus failed,
            @Param("message") String message,
            @Param("now") Instant now);
}
