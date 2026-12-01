package com.codelens.staticanalysis;

import com.codelens.analysis.model.Language;
import java.util.List;

/**
 * A static analysis tool. To add an analyzer for another language, implement
 * this interface as a Spring bean; {@link StaticAnalysisService} picks it up.
 *
 * <p>Implementations must only parse the code. They must never execute it.
 */
public interface StaticAnalyzer {

    /** Name shown to users and stored with findings, for example {@code semgrep}. */
    String name();

    boolean supports(Language language);

    /** Whether the tool is enabled and installed. Unavailable analyzers are skipped. */
    boolean isAvailable();

    /**
     * @throws StaticAnalysisException when the tool fails; the pipeline carries
     *                                 on without this analyzer's findings
     */
    List<StaticFinding> analyze(Language language, String sourceCode);
}
