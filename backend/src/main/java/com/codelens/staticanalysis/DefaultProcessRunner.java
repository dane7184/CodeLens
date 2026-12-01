package com.codelens.staticanalysis;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;

/**
 * Starts analyzer processes with an argument list (never through a shell), a
 * hard timeout and a cap on captured output.
 */
@Component
public class DefaultProcessRunner implements ProcessRunner {

    private static final int MAX_OUTPUT_BYTES = 5 * 1024 * 1024;

    @Override
    public ProcessResult run(List<String> command, Path workingDirectory, String stdin, Duration timeout) {
        ProcessBuilder builder = new ProcessBuilder(command);
        // Python-based tools otherwise use the platform code page on Windows.
        builder.environment().put("PYTHONUTF8", "1");
        if (workingDirectory != null) {
            builder.directory(workingDirectory.toFile());
        }
        Process process;
        try {
            process = builder.start();
        } catch (IOException ex) {
            throw new StaticAnalysisException("Could not start " + command.get(0) + ": " + ex.getMessage(), ex);
        }

        CompletableFuture<String> stdout = CompletableFuture.supplyAsync(() -> read(process.getInputStream()));
        CompletableFuture<String> stderr = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
        try {
            try (OutputStream out = process.getOutputStream()) {
                if (stdin != null) {
                    out.write(stdin.getBytes(StandardCharsets.UTF_8));
                }
            } catch (IOException ignored) {
                // The process may exit without reading its input; the exit code tells the story.
            }
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new StaticAnalysisException(command.get(0) + " timed out after " + timeout.toSeconds() + "s");
            }
            return new ProcessResult(
                    process.exitValue(),
                    stdout.get(5, TimeUnit.SECONDS),
                    stderr.get(5, TimeUnit.SECONDS));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new StaticAnalysisException(command.get(0) + " was interrupted", ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new StaticAnalysisException("Could not read output of " + command.get(0), ex);
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        }
    }

    private static String read(InputStream stream) {
        try (stream) {
            byte[] bytes = stream.readNBytes(MAX_OUTPUT_BYTES);
            // Keep draining so a chatty process cannot block on a full pipe.
            stream.transferTo(OutputStream.nullOutputStream());
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return "";
        }
    }
}
