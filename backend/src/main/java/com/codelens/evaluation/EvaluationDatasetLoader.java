package com.codelens.evaluation;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the database copy of the benchmark in step with the files under
 * {@code resources/evaluation}. The files are the source of truth, so the
 * dataset is versioned with the code and every run uses the same cases.
 */
@Component
public class EvaluationDatasetLoader {

    private static final Logger log = LoggerFactory.getLogger(EvaluationDatasetLoader.class);
    private static final String ROOT = "evaluation/";

    /** One entry of dataset.json. */
    record CaseDefinition(
            String id,
            String title,
            Language language,
            IssueCategory category,
            Severity severity,
            String sourceFile,
            String correctedFile,
            String expectedIssue,
            int expectedStartLine,
            int expectedEndLine,
            boolean expectedDetected,
            MatchRules matchRules,
            FixChecks fixChecks) {
    }

    private final EvaluationDatasetRepository repository;
    private final ObjectMapper objectMapper;

    public EvaluationDatasetLoader(EvaluationDatasetRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void synchronize() {
        List<CaseDefinition> definitions = readDefinitions();
        Set<String> ids = new HashSet<>();
        int order = 0;
        for (CaseDefinition definition : definitions) {
            if (!ids.add(definition.id())) {
                throw new IllegalStateException("Duplicate evaluation case id: " + definition.id());
            }
            repository.save(toEntity(definition, order++));
        }
        // Cases removed from the files disappear along with their past results.
        repository.findAll().stream()
                .filter(existing -> !ids.contains(existing.getId()))
                .forEach(repository::delete);
        log.info("Evaluation dataset synchronized: {} cases", definitions.size());
    }

    List<CaseDefinition> readDefinitions() {
        try (InputStream in = new ClassPathResource(ROOT + "dataset.json").getInputStream()) {
            return objectMapper.readValue(in, new TypeReference<>() { });
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the evaluation dataset", ex);
        }
    }

    private EvaluationDataset toEntity(CaseDefinition definition, int order) {
        String source = readCaseFile(definition.sourceFile());
        long lines = source.lines().count();
        if (definition.expectedStartLine() < 1 || definition.expectedEndLine() < definition.expectedStartLine()
                || definition.expectedEndLine() > lines) {
            throw new IllegalStateException("Expected lines of case %s fall outside its %d-line source"
                    .formatted(definition.id(), lines));
        }
        EvaluationDataset dataset = new EvaluationDataset();
        dataset.setId(definition.id());
        dataset.setSortOrder(order);
        dataset.setTitle(definition.title());
        dataset.setLanguage(definition.language());
        dataset.setCategory(definition.category());
        dataset.setSeverity(definition.severity());
        dataset.setSourceCode(source);
        dataset.setExpectedIssue(definition.expectedIssue());
        dataset.setExpectedStartLine(definition.expectedStartLine());
        dataset.setExpectedEndLine(definition.expectedEndLine());
        dataset.setCorrectedReferenceCode(readCaseFile(definition.correctedFile()));
        dataset.setExpectedDetected(definition.expectedDetected());
        try {
            dataset.setMatchRules(objectMapper.writeValueAsString(definition.matchRules()));
            dataset.setFixChecks(objectMapper.writeValueAsString(definition.fixChecks()));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not serialize rules of case " + definition.id(), ex);
        }
        return dataset;
    }

    private static String readCaseFile(String name) {
        try (InputStream in = new ClassPathResource(ROOT + "cases/" + name).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException ex) {
            throw new UncheckedIOException("Missing evaluation case file: " + name, ex);
        }
    }
}
