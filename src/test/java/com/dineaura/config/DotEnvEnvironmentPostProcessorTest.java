package com.dineaura.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.logging.DeferredLogs;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DotEnvEnvironmentPostProcessorTest {
    @TempDir
    Path root;

    private final DotEnvEnvironmentPostProcessor processor = new DotEnvEnvironmentPostProcessor(new DeferredLogs());

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    // ---- cu phap file .env ----

    @Test
    void parseHandlesCommentsBlankLinesExportQuotesAndEqualsInsideValues() {
        Map<String, Object> vars = DotEnvEnvironmentPostProcessor.parse(List.of(
                "﻿# bien moi truong",
                "",
                "PLAIN=abc",
                "  SPACED  =  padded value  ",
                "export EXPORTED=yes",
                "QUOTED=\"co dau cach\"",
                "SINGLE='don'",
                "URI=mongodb+srv://u:p@host/db?retryWrites=true&w=majority",
                "TRAILING=value # ghi chu cuoi dong",
                "HASH_INSIDE=pass#word",
                "EMPTY=",
                "no_equals_sign",
                "=missing_key",
                "bad key=1"));

        assertThat(vars)
                .containsEntry("PLAIN", "abc")
                .containsEntry("SPACED", "padded value")
                .containsEntry("EXPORTED", "yes")
                .containsEntry("QUOTED", "co dau cach")
                .containsEntry("SINGLE", "don")
                .containsEntry("URI", "mongodb+srv://u:p@host/db?retryWrites=true&w=majority")
                .containsEntry("TRAILING", "value")
                .containsEntry("HASH_INSIDE", "pass#word")
                .containsEntry("EMPTY", "")
                .doesNotContainKeys("no_equals_sign", "", "bad key");
    }

    // ---- tim file theo thu muc chay ----

    @Test
    void findsTheFileInTheWorkingDirectoryAndInItsParents() throws IOException {
        Path project = root.resolve("SWP_391");
        write(project.resolve(".env"), "A=1");
        Files.createDirectories(project.resolve("src/main"));

        assertThat(DotEnvEnvironmentPostProcessor.find(project)).isEqualTo(project.resolve(".env"));
        // VS Code co the chay voi thu muc lam viec la SWP_391/src
        assertThat(DotEnvEnvironmentPostProcessor.find(project.resolve("src"))).isEqualTo(project.resolve(".env"));
        assertThat(DotEnvEnvironmentPostProcessor.find(project.resolve("src/main"))).isEqualTo(project.resolve(".env"));
    }

    @Test
    void findsTheFileInAChildProjectWhenRunFromItsParentFolder() throws IOException {
        write(root.resolve("SWP_391/pom.xml"), "<project/>");
        write(root.resolve("SWP_391/.env"), "A=1");
        write(root.resolve("customer-fe/.env"), "VITE_X=1");   // khong phai project Maven -> bo qua
        write(root.resolve("other/.env"), "B=2");

        assertThat(DotEnvEnvironmentPostProcessor.find(root)).isEqualTo(root.resolve("SWP_391/.env"));
    }

    @Test
    void returnsNullWhenThereIsNoEnvFileAnywhere() throws IOException {
        // thu muc rat sau de viec di len toi da 4 cap cha khong cham toi .env that cua may dang chay test
        Path deep = root.resolve("a/b/c/d/e/f");
        Files.createDirectories(deep);
        assertThat(DotEnvEnvironmentPostProcessor.find(deep)).isNull();

        write(root.resolve("x1/x2/x3/x4/proj/pom.xml"), "<project/>");   // co pom.xml nhung khong co .env
        Files.createDirectories(root.resolve("x1/x2/x3/x4/proj/src"));
        assertThat(DotEnvEnvironmentPostProcessor.find(root.resolve("x1/x2/x3/x4/proj/src"))).isNull();
    }

    // ---- nap vao Environment ----

    @Test
    void envFileValuesHaveTheLowestPrecedence() throws IOException {
        write(root.resolve(".env"), "FROM_FILE=file\nOVERRIDDEN=file\nMONGODB_URI=mongodb://dotenv-host:1/db\n");
        MockEnvironment env = new MockEnvironment()
                .withProperty("OVERRIDDEN", "os")
                .withProperty("spring.data.mongodb.uri", "${MONGODB_URI:${CONNECTION_STRING:mongodb://localhost:27017/dineaura}}");

        processor.apply(env, root);

        assertThat(env.getProperty("FROM_FILE")).isEqualTo("file");
        assertThat(env.getProperty("OVERRIDDEN")).as("bien moi truong / IDE thang file .env").isEqualTo("os");
        assertThat(env.getProperty("spring.data.mongodb.uri")).isEqualTo("mongodb://dotenv-host:1/db");
        assertThat(env.getPropertySources().get(DotEnvEnvironmentPostProcessor.SOURCE_NAME))
                .isInstanceOf(MapPropertySource.class);
        // phai la nguon cuoi cung
        assertThat(env.getPropertySources().stream().reduce((a, b) -> b).orElseThrow().getName())
                .isEqualTo(DotEnvEnvironmentPostProcessor.SOURCE_NAME);
    }

    @Test
    void legacyConnectionStringNameIsAcceptedAsTheMongoUri() throws IOException {
        write(root.resolve(".env"), "CONNECTION_STRING=mongodb+srv://user:secret@cluster0.example.net/mydb?retryWrites=true\n");
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.data.mongodb.uri", "${MONGODB_URI:${CONNECTION_STRING:mongodb://localhost:27017/dineaura}}");

        processor.apply(env, root);

        assertThat(env.getProperty("spring.data.mongodb.uri")).startsWith("mongodb+srv://user:");
        assertThat(env.getProperty("spring.data.mongodb.uri")).doesNotContain("localhost");
    }

    @Test
    void noEnvFileLeavesTheDefaultsAlone() throws IOException {
        Path deep = root.resolve("a/b/c/d/e/f");
        Files.createDirectories(deep);
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.data.mongodb.uri", "${MONGODB_URI:${CONNECTION_STRING:mongodb://localhost:27017/dineaura}}");

        processor.apply(env, deep);

        assertThat(env.getProperty("spring.data.mongodb.uri")).isEqualTo("mongodb://localhost:27017/dineaura");
        assertThat(env.getPropertySources().get(DotEnvEnvironmentPostProcessor.SOURCE_NAME)).isNull();
    }

    @Test
    void canBeDisabledAndMalformedMongoUriDoesNotCrashStartup() throws IOException {
        write(root.resolve(".env"), "X=1\n");
        MockEnvironment disabled = new MockEnvironment().withProperty("dotenv.enabled", "false");
        processor.apply(disabled, root);
        assertThat(disabled.getProperty("X")).isNull();

        write(root.resolve("bad/.env"), "MONGODB_URI=khong-phai-uri\n");
        MockEnvironment bad = new MockEnvironment().withProperty("spring.data.mongodb.uri", "${MONGODB_URI:x}");
        processor.apply(bad, root.resolve("bad"));   // chi ghi log canh bao, khong nem loi
        assertThat(bad.getProperty("MONGODB_URI")).isEqualTo("khong-phai-uri");
    }
}
