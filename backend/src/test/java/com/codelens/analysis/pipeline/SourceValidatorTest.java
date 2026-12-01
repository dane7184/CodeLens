package com.codelens.analysis.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.codelens.analysis.model.Language;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.common.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SourceValidatorTest {

    private final SourceValidator validator = new SourceValidator(new CodeLensProperties(
            null, new CodeLensProperties.Analysis(100, 5, 1, 1, null), null, null, null));

    @Test
    void acceptsOrdinaryCodeAndNormalizesLineEndings() {
        assertThat(validator.validate("a = 1\r\nb = 2\rc = 3\n")).isEqualTo("a = 1\nb = 2\nc = 3\n");
    }

    @Test
    void rejectsEmptyAndBlankInput() {
        assertCode(null, "SOURCE_EMPTY");
        assertCode("", "SOURCE_EMPTY");
        assertCode(" \n\t ", "SOURCE_EMPTY");
    }

    @Test
    void rejectsInputOverTheCharacterLimit() {
        assertCode("x".repeat(101), "SOURCE_TOO_LARGE");
        assertThat(validator.validate("x".repeat(100))).hasSize(100);
    }

    @Test
    void rejectsInputOverTheLineLimit() {
        assertCode("1\n2\n3\n4\n5\n6", "SOURCE_TOO_LARGE");
        assertThat(validator.validate("1\n2\n3\n4\n5\n")).isNotEmpty();
    }

    @Test
    void rejectsBinaryContent() {
        assertCode("abc\u0000def", "SOURCE_NOT_TEXT");
        assertCode("\u0001\u0002\u0003\u0004 x", "SOURCE_NOT_TEXT");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "'' | 0",
            "one | 1",
            "'one\n' | 1",
            "'one\ntwo' | 2",
            "'one\n\nthree\n' | 3",
    })
    void countsLinesLikeAnEditor(String source, int expected) {
        assertThat(SourceValidator.countLines(source)).isEqualTo(expected);
    }

    @Test
    void detectsEachSupportedLanguage() {
        LanguageDetector detector = new LanguageDetector();

        assertThat(detector.detect("package a;\nimport java.util.List;\npublic class A {\n  public void run() {}\n}"))
                .contains(Language.JAVA);
        assertThat(detector.detect("import os\n\ndef main():\n    print(os.getcwd())\n\nclass A:\n    pass\n"))
                .contains(Language.PYTHON);
        assertThat(detector.detect("SELECT id, name FROM users WHERE id = 1 ORDER BY name;"))
                .contains(Language.SQL);
        assertThat(detector.detect("const fs = require('fs');\nfunction read(p) { console.log(p); }\nmodule.exports = read;"))
                .contains(Language.JAVASCRIPT);
        assertThat(detector.detect("x = 1")).isEmpty();
    }

    @Test
    void doesNotWarnAboutJavaScriptAnalyzedAsTypeScript() {
        LanguageDetector detector = new LanguageDetector();
        String js = "const fs = require('fs');\nfunction read(p) { console.log(p); }\nmodule.exports = read;";

        assertThat(detector.mismatchWarning(Language.TYPESCRIPT, js)).isEmpty();
        assertThat(detector.mismatchWarning(Language.JAVASCRIPT, js)).isEmpty();
        assertThat(detector.mismatchWarning(Language.PYTHON, js)).isPresent();
    }

    private void assertCode(String source, String expectedCode) {
        assertThatThrownBy(() -> validator.validate(source))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(expectedCode);
                    assertThat(ex.getStatus().value()).isEqualTo(422);
                });
    }
}
