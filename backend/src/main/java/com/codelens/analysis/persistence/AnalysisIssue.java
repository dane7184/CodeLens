package com.codelens.analysis.persistence;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;
import com.codelens.analysis.pipeline.Finding;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "analysis_issues")
@Getter
@Setter
@NoArgsConstructor
public class AnalysisIssue {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_id", nullable = false, updatable = false)
    private Analysis analysis;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false, length = 300)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private IssueCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Severity severity;

    private Double confidence;

    @Column(name = "start_line")
    private Integer startLine;

    @Column(name = "end_line")
    private Integer endLine;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "root_cause", columnDefinition = "text")
    private String rootCause;

    @Column(columnDefinition = "text")
    private String impact;

    @Column(name = "suggested_fix", columnDefinition = "text")
    private String suggestedFix;

    @Column(name = "corrected_code", columnDefinition = "text")
    private String correctedCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 10)
    private SourceType sourceType;

    @Column(length = 50)
    private String tool;

    @Column(name = "rule_id", length = 200)
    private String ruleId;

    public static AnalysisIssue from(Finding finding) {
        AnalysisIssue issue = new AnalysisIssue();
        issue.id = UUID.randomUUID();
        issue.title = truncate(finding.title(), 300);
        issue.category = finding.category();
        issue.severity = finding.severity();
        issue.confidence = finding.confidence();
        issue.startLine = finding.startLine();
        issue.endLine = finding.endLine();
        issue.description = finding.description();
        issue.rootCause = finding.rootCause();
        issue.impact = finding.impact();
        issue.suggestedFix = finding.suggestedFix();
        issue.correctedCode = finding.correctedCode();
        issue.sourceType = finding.sourceType();
        issue.tool = truncate(finding.tool(), 50);
        issue.ruleId = truncate(finding.ruleId(), 200);
        return issue;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
