package com.codelens.evaluation;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One benchmark case: a snippet with a single known defect. */
@Entity
@Table(name = "evaluation_datasets")
@Getter
@Setter
@NoArgsConstructor
public class EvaluationDataset {

    @Id
    @Column(length = 60)
    private String id;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Language language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private IssueCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Severity severity;

    @Column(name = "source_code", nullable = false, columnDefinition = "text")
    private String sourceCode;

    @Column(name = "expected_issue", nullable = false, columnDefinition = "text")
    private String expectedIssue;

    @Column(name = "expected_start_line", nullable = false)
    private int expectedStartLine;

    @Column(name = "expected_end_line", nullable = false)
    private int expectedEndLine;

    @Column(name = "corrected_reference_code", nullable = false, columnDefinition = "text")
    private String correctedReferenceCode;

    /** JSON form of {@link MatchRules}. */
    @Column(name = "match_rules", nullable = false, columnDefinition = "text")
    private String matchRules;

    /** JSON form of {@link FixChecks}. */
    @Column(name = "fix_checks", nullable = false, columnDefinition = "text")
    private String fixChecks;

    /** The expected detection result: whether a correct analyzer reports the issue. */
    @Column(name = "expected_detected", nullable = false)
    private boolean expectedDetected;
}
