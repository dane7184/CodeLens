package com.codelens.evaluation;

/**
 * Detection metrics for an evaluation run.
 *
 * <ul>
 *   <li>Detection rate (recall) = TP / (TP + FN)</li>
 *   <li>Precision = TP / (TP + FP)</li>
 *   <li>F1 = 2 × Precision × Recall / (Precision + Recall)</li>
 * </ul>
 *
 * A ratio whose denominator is zero is undefined and reported as null rather
 * than as 0 or 1, so an empty run cannot look perfect or broken.
 */
public record EvaluationMetrics(
        int truePositives,
        int falsePositives,
        int falseNegatives,
        Double detectionRate,
        Double precision,
        Double f1Score) {

    public static EvaluationMetrics of(int truePositives, int falsePositives, int falseNegatives) {
        if (truePositives < 0 || falsePositives < 0 || falseNegatives < 0) {
            throw new IllegalArgumentException("Counts must not be negative");
        }
        Double recall = ratio(truePositives, truePositives + falseNegatives);
        Double precision = ratio(truePositives, truePositives + falsePositives);
        Double f1 = null;
        if (recall != null && precision != null) {
            f1 = recall + precision == 0 ? 0.0 : 2 * precision * recall / (precision + recall);
        }
        return new EvaluationMetrics(truePositives, falsePositives, falseNegatives, recall, precision, f1);
    }

    /** Share of detected issues whose suggested fix passed validation; null when nothing was detected. */
    public static Double fixValidationRate(int validated, int attempted) {
        return ratio(validated, attempted);
    }

    private static Double ratio(int numerator, int denominator) {
        return denominator == 0 ? null : (double) numerator / denominator;
    }
}
