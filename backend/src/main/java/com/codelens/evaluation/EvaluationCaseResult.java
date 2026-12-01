package com.codelens.evaluation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "evaluation_case_results")
@Getter
@Setter
@NoArgsConstructor
public class EvaluationCaseResult {

    public enum Outcome {
        /** The expected issue was reported: a true positive. */
        DETECTED,
        /** The analysis ran but did not report the expected issue: a false negative. */
        MISSED,
        /** The analysis could not be completed. Counted as a false negative. */
        ERROR
    }

    @Id
    private UUID id;

    @Column(name = "run_id", nullable = false, updatable = false)
    private UUID runId;

    @Column(name = "dataset_id", nullable = false, updatable = false, length = 60)
    private String datasetId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Outcome outcome;

    @Column(name = "reported_issues", nullable = false)
    private int reportedIssues;

    @Column(name = "false_positives", nullable = false)
    private int falsePositives;

    @Column(name = "matched_title", length = 300)
    private String matchedTitle;

    @Column(name = "matched_start")
    private Integer matchedStart;

    @Column(name = "matched_end")
    private Integer matchedEnd;

    @Column(name = "matched_source", length = 10)
    private String matchedSource;

    @Column(name = "fix_validated")
    private Boolean fixValidated;

    @Column(name = "fix_note", length = 500)
    private String fixNote;

    /** JSON array of every reported finding with its classification. */
    @Column(columnDefinition = "text")
    private String findings;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    public EvaluationCaseResult(UUID runId, String datasetId, int sortOrder) {
        this.id = UUID.randomUUID();
        this.runId = runId;
        this.datasetId = datasetId;
        this.sortOrder = sortOrder;
    }
}
