package com.codelens.evaluation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "evaluation_runs")
@Getter
@Setter
@NoArgsConstructor
public class EvaluationRun {

    public enum Status {
        RUNNING,
        COMPLETED,
        FAILED
    }

    @Id
    private UUID id;

    @Column(name = "started_by")
    private UUID startedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "total_cases", nullable = false)
    private int totalCases;

    @Column(name = "completed_cases", nullable = false)
    private int completedCases;

    @Column(name = "true_positives", nullable = false)
    private int truePositives;

    @Column(name = "false_positives", nullable = false)
    private int falsePositives;

    @Column(name = "false_negatives", nullable = false)
    private int falseNegatives;

    @Column(name = "detection_rate")
    private Double detectionRate;

    @Column(name = "precision_score")
    private Double precision;

    @Column(name = "f1_score")
    private Double f1Score;

    @Column(name = "fixes_attempted", nullable = false)
    private int fixesAttempted;

    @Column(name = "fixes_validated", nullable = false)
    private int fixesValidated;

    @Column(name = "fix_validation_rate")
    private Double fixValidationRate;

    @Column(name = "llm_provider", length = 50)
    private String llmProvider;

    @Column(name = "llm_model", length = 100)
    private String llmModel;

    @Column(name = "static_tools", length = 200)
    private String staticTools;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    public EvaluationRun(UUID startedBy, int totalCases, String llmProvider, String llmModel, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.startedBy = startedBy;
        this.totalCases = totalCases;
        this.llmProvider = llmProvider;
        this.llmModel = llmModel;
        this.status = Status.RUNNING;
        this.createdAt = createdAt;
    }
}
