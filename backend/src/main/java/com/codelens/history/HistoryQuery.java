package com.codelens.history;

import com.codelens.analysis.model.Language;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * @param text     matched against the title and the source code, case-insensitively
 * @param from     first day to include, in {@code zone}
 * @param to       last day to include, in {@code zone}
 */
public record HistoryQuery(String text, Language language, LocalDate from, LocalDate to, ZoneId zone, int page, int size) {
}
