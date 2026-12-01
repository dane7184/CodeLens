package com.codelens.staticanalysis;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/** Runs an external analyzer process. An interface so analyzers can be tested without the tools installed. */
public interface ProcessRunner {

    /**
     * @param stdin text to write to the process, or null
     * @throws StaticAnalysisException when the process cannot start or times out
     */
    ProcessResult run(List<String> command, Path workingDirectory, String stdin, Duration timeout);

    record ProcessResult(int exitCode, String stdout, String stderr) {
    }
}
