package com.codelens.analysis.persistence;

import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.AnalysisStage;
import com.codelens.analysis.model.AnalysisStatus;
import com.codelens.analysis.model.Language;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "analyses")
@Getter
@Setter
@NoArgsConstructor
public class Analysis {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Language language;

    @Enumerated(EnumType.STRING)
    @Column(name = "analysis_mode", nullable = false, length = 20)
    private AnalysisMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "analysis_depth", nullable = false, length = 20)
    private AnalysisDepth depth;

    @Column(name = "source_code", nullable = false, columnDefinition = "text")
    private String sourceCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AnalysisStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AnalysisStage stage;

    @Column(columnDefinition = "text")
    private String summary;

    /** JSON form of {@link com.codelens.analysis.pipeline.Explanation}. */
    @Column(columnDefinition = "text")
    private String explanation;

    @Column(name = "corrected_code", columnDefinition = "text")
    private String correctedCode;

    @Column(name = "issue_count", nullable = false)
    private int issueCount;

    @Column(name = "llm_provider", length = 50)
    private String llmProvider;

    @Column(name = "llm_model", length = 100)
    private String llmModel;

    /** Comma-separated names of the static analyzers that ran. */
    @Column(name = "static_tools", length = 200)
    private String staticTools;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @OneToMany(mappedBy = "analysis", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("sortOrder ASC")
    private List<AnalysisIssue> issues = new ArrayList<>();

    public Analysis(
            UUID userId,
            String title,
            Language language,
            AnalysisMode mode,
            AnalysisDepth depth,
            String sourceCode,
            Instant createdAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.title = title;
        this.language = language;
        this.mode = mode;
        this.depth = depth;
        this.sourceCode = sourceCode;
        this.status = AnalysisStatus.PENDING;
        this.stage = AnalysisStage.QUEUED;
        this.createdAt = createdAt;
    }

    public void addIssue(AnalysisIssue issue) {
        issue.setAnalysis(this);
        issue.setSortOrder(issues.size());
        issues.add(issue);
    }
}
