package com.codelens.staticanalysis;

public class StaticAnalysisException extends RuntimeException {

    public StaticAnalysisException(String message) {
        super(message);
    }

    public StaticAnalysisException(String message, Throwable cause) {
        super(message, cause);
    }
}
