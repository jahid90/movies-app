package io.jahiduls.movies;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DockerfileTest {

    private static final Path DOCKERFILE = Paths.get("Dockerfile");
    private static final Path DOCKERIGNORE = Paths.get(".dockerignore");

    @Test
    void usesMultiStageTemurinLtsAndNonRootUser() throws IOException {
        String content = new String(Files.readAllBytes(DOCKERFILE), StandardCharsets.UTF_8);
        List<String> lines = Arrays.stream(content.split("\\R"))
                .map(String::trim)
                .collect(Collectors.toList());

        assertThat(content)
                .contains("FROM docker.io/library/eclipse-temurin:21-jdk AS builder")
                .contains("FROM docker.io/library/eclipse-temurin:21-jre-alpine")
                .contains("COPY --from=builder --chown=app:app /workspace/app.jar /app/app.jar")
                .doesNotContain("openjdk:11")
                .doesNotContain("./target/*.jar");

        assertThat(lines)
                .contains("USER app")
                .doesNotContain("USER root");
    }

    @Test
    void dockerignoreExcludesGradleCacheAndBuildOutputs() throws IOException {
        List<String> entries = Files.readAllLines(DOCKERIGNORE, StandardCharsets.UTF_8).stream()
                .map(String::trim)
                .collect(Collectors.toList());

        assertThat(entries).contains(".gradle", "build");
    }
}
