package io.github.wesleyosantos91;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class DotEnv {

    private static final Path ENV_FILE = Path.of("..", ".env");

    private DotEnv() {
    }

    public static Optional<String> get(String key) {
        if (!Files.exists(ENV_FILE)) {
            return Optional.empty();
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(ENV_FILE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return lines.stream()
                .map(String::trim)
                .filter(line -> line.startsWith(key + "="))
                .map(line -> line.substring(key.length() + 1).trim())
                .filter(value -> !value.isBlank())
                .findFirst();
    }
}
