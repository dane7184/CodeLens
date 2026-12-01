package com.codelens.analysis.model;

public enum Language {
    JAVA("Java", "java"),
    JAVASCRIPT("JavaScript", "js"),
    TYPESCRIPT("TypeScript", "ts"),
    PYTHON("Python", "py"),
    SQL("SQL", "sql");

    private final String displayName;
    private final String fileExtension;

    Language(String displayName, String fileExtension) {
        this.displayName = displayName;
        this.fileExtension = fileExtension;
    }

    public String displayName() {
        return displayName;
    }

    public String fileExtension() {
        return fileExtension;
    }
}
