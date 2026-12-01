package com.codelens.analysis.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.AnalysisStatus;
import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;
import com.codelens.analysis.pipeline.Finding;
import com.codelens.user.User;
import com.codelens.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

/** Repository queries against the schema created by the real Flyway migrations. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class AnalysisRepositoryTest {

    @Autowired
    private AnalysisRepository analysisRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        alice = userRepository.save(user());
        bob = userRepository.save(user());
    }

    @Test
    void savesAnAnalysisWithItsIssuesInOrder() {
        Analysis analysis = analysis(alice, Language.JAVA);
        analysis.addIssue(AnalysisIssue.from(finding("First", Severity.CRITICAL, 0.9, 4)));
        analysis.addIssue(AnalysisIssue.from(finding("Second", Severity.LOW, null, null)));
        analysisRepository.saveAndFlush(analysis);
        entityManager.clear();

        Analysis loaded = analysisRepository.findById(analysis.getId()).orElseThrow();

        assertThat(loaded.getSourceCode()).isEqualTo("class A {}");
        assertThat(loaded.getStatus()).isEqualTo(AnalysisStatus.PENDING);
        assertThat(loaded.getIssues()).extracting(AnalysisIssue::getTitle).containsExactly("First", "Second");
        // Unknown locations and rule-based findings keep their nulls.
        assertThat(loaded.getIssues().get(1).getStartLine()).isNull();
        assertThat(loaded.getIssues().get(1).getConfidence()).isNull();
    }

    @Test
    void findByIdAndUserIdOnlyReturnsTheOwnersAnalysis() {
        Analysis analysis = analysisRepository.saveAndFlush(analysis(alice, Language.JAVA));

        assertThat(analysisRepository.findByIdAndUserId(analysis.getId(), alice.getId())).isPresent();
        assertThat(analysisRepository.findByIdAndUserId(analysis.getId(), bob.getId())).isEmpty();
    }

    @Test
    void deleteOwnedDoesNothingForAnotherUser() {
        Analysis analysis = analysisRepository.saveAndFlush(analysis(alice, Language.JAVA));

        assertThat(analysisRepository.deleteOwned(analysis.getId(), bob.getId())).isZero();
        assertThat(analysisRepository.deleteOwned(analysis.getId(), alice.getId())).isEqualTo(1);
    }

    @Test
    void deletingAnAnalysisRemovesItsIssues() {
        Analysis analysis = analysis(alice, Language.JAVA);
        analysis.addIssue(AnalysisIssue.from(finding("Only", Severity.HIGH, 0.5, 1)));
        analysisRepository.saveAndFlush(analysis);

        analysisRepository.delete(analysis);
        analysisRepository.flush();

        Long remaining = entityManager
                .createQuery("select count(i) from AnalysisIssue i where i.analysis.id = :id", Long.class)
                .setParameter("id", analysis.getId())
                .getSingleResult();
        assertThat(remaining).isZero();
    }

    @Test
    void aggregatesAreScopedToOneUser() {
        Analysis java = analysis(alice, Language.JAVA);
        java.addIssue(AnalysisIssue.from(finding("A", Severity.CRITICAL, 0.9, 1)));
        java.addIssue(AnalysisIssue.from(finding("B", Severity.HIGH, 0.9, 2)));
        java.addIssue(AnalysisIssue.from(finding("C", Severity.HIGH, 0.9, 3)));
        Analysis python = analysis(alice, Language.PYTHON);
        Analysis bobs = analysis(bob, Language.SQL);
        bobs.addIssue(AnalysisIssue.from(finding("Bob's", Severity.CRITICAL, 0.9, 1)));
        analysisRepository.saveAllAndFlush(List.of(java, python, bobs));

        assertThat(analysisRepository.countByUserId(alice.getId())).isEqualTo(2);
        assertThat(analysisRepository.countByLanguage(alice.getId()))
                .extracting(row -> row[0], row -> row[1])
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(Language.JAVA, 1L),
                        org.assertj.core.groups.Tuple.tuple(Language.PYTHON, 1L));
        assertThat(analysisRepository.countIssuesBySeverity(alice.getId()))
                .extracting(row -> row[0], row -> row[1])
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(Severity.CRITICAL, 1L),
                        org.assertj.core.groups.Tuple.tuple(Severity.HIGH, 2L));
        assertThat(analysisRepository.findCreatedAtSince(alice.getId(), Instant.parse("2020-01-01T00:00:00Z")))
                .hasSize(2);
        assertThat(analysisRepository.findCreatedAtSince(alice.getId(), Instant.now().plusSeconds(60))).isEmpty();
    }

    @Test
    void failUnfinishedOnlyTouchesPendingAndRunningAnalyses() {
        Analysis pending = analysis(alice, Language.JAVA);
        Analysis completed = analysis(alice, Language.JAVA);
        completed.setStatus(AnalysisStatus.COMPLETED);
        analysisRepository.saveAllAndFlush(List.of(pending, completed));

        int changed = analysisRepository.failUnfinished(
                List.of(AnalysisStatus.PENDING, AnalysisStatus.RUNNING), AnalysisStatus.FAILED, "interrupted",
                Instant.now());
        entityManager.clear();

        assertThat(changed).isEqualTo(1);
        assertThat(analysisRepository.findById(pending.getId()).orElseThrow().getStatus())
                .isEqualTo(AnalysisStatus.FAILED);
        assertThat(analysisRepository.findById(completed.getId()).orElseThrow().getStatus())
                .isEqualTo(AnalysisStatus.COMPLETED);
    }

    @Test
    void emailsAreUnique() {
        User duplicate = new User(alice.getEmail(), "someone-else", "hash");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> userRepository.saveAndFlush(duplicate))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private static Analysis analysis(User owner, Language language) {
        return new Analysis(owner.getId(), "Title", language, AnalysisMode.FULL, AnalysisDepth.STANDARD,
                "class A {}", Instant.now());
    }

    private static Finding finding(String title, Severity severity, Double confidence, Integer line) {
        return new Finding(title, IssueCategory.BUG, severity, confidence, line, line, "description", null, null,
                null, null, confidence == null ? SourceType.STATIC : SourceType.AI, null, null);
    }

    private static User user() {
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        return new User("user-" + suffix + "@example.com", "u" + suffix, "hash");
    }
}
