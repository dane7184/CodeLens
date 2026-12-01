package com.codelens.analysis.pipeline;

import com.codelens.common.config.CodeLensProperties;
import com.codelens.common.error.ApiException;
import org.springframework.stereotype.Component;

/**
 * First pipeline step: rejects input that is empty, too large or not text,
 * before any analyzer or model sees it.
 */
@Component
public class SourceValidator {

    private final int maxChars;
    private final int maxLines;

    public SourceValidator(CodeLensProperties properties) {
        this.maxChars = properties.analysis().maxSourceChars();
        this.maxLines = properties.analysis().maxSourceLines();
    }

    /** Returns the source with normalized line endings, or throws a client error. */
    public String validate(String sourceCode) {
        if (sourceCode == null || sourceCode.isBlank()) {
            throw ApiException.unprocessable("SOURCE_EMPTY", "Enter some code to analyze.");
        }
        if (sourceCode.length() > maxChars) {
            throw ApiException.unprocessable("SOURCE_TOO_LARGE",
                    "The code is too long. The limit is %,d characters.".formatted(maxChars));
        }
        if (looksBinary(sourceCode)) {
            throw ApiException.unprocessable("SOURCE_NOT_TEXT", "The input does not look like source code text.");
        }
        String normalized = sourceCode.replace("\r\n", "\n").replace('\r', '\n');
        if (countLines(normalized) > maxLines) {
            throw ApiException.unprocessable("SOURCE_TOO_LARGE",
                    "The code has too many lines. The limit is %,d lines.".formatted(maxLines));
        }
        return normalized;
    }

    public static int countLines(String source) {
        if (source.isEmpty()) {
            return 0;
        }
        int lines = 1;
        for (int i = 0; i < source.length(); i++) {
            if (source.charAt(i) == '\n' && i < source.length() - 1) {
                lines++;
            }
        }
        return lines;
    }

    private static boolean looksBinary(String source) {
        int control = 0;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == 0) {
                return true;
            }
            if (c < 0x20 && c != '\n' && c != '\r' && c != '\t' && c != '\f') {
                control++;
            }
        }
        return control > source.length() / 20;
    }
}
