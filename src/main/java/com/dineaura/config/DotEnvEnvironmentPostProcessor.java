package com.dineaura.config;

import com.mongodb.ConnectionString;
import org.apache.commons.logging.Log;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.boot.logging.DeferredLogFactory;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Tu nap file {@code .env} (dang {@code KEY=value}) vao Environment cua Spring, KHONG phu thuoc thu muc dang chay
 * (VS Code / IntelliJ / {@code mvn spring-boot:run} moi noi dat thu muc lam viec mot kieu).
 *
 * <p>Tim {@code .env} o thu muc hien tai roi len toi {@value #MAX_LEVELS_UP} cap cha; neu chua thay thi tim trong cac
 * thu muc con co {@code pom.xml} (truong hop mo thu muc cha cua project). Gia tri duoc nap voi do uu tien THAP NHAT:
 * bien moi truong cua he dieu hanh / IDE va {@code application.yml} luon thang. Chi ghi log ten file va so bien,
 * khong bao gio ghi gia tri (mat khau, token).
 *
 * <p>Tat bang {@code -Ddotenv.enabled=false} (test tu dong tat de khong phu thuoc may tung nguoi).
 */
public class DotEnvEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {
    static final String SOURCE_NAME = "dotenv";
    static final String ENV_FILE = ".env";
    static final int MAX_LEVELS_UP = 4;

    private final Log log;

    public DotEnvEnvironmentPostProcessor(DeferredLogFactory logFactory) {
        this.log = logFactory.getLog(DotEnvEnvironmentPostProcessor.class);
    }

    /** Chay sau khi application.yml da nap xong de doc duoc Mongo URI da ghep cuoi cung. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        apply(environment, Path.of(System.getProperty("user.dir", ".")));
    }

    void apply(ConfigurableEnvironment environment, Path workingDir) {
        if (!environment.getProperty("dotenv.enabled", Boolean.class, true)) return;

        Path file = find(workingDir);
        if (file == null) {
            log.info("Khong tim thay file .env (thu muc chay: " + workingDir.toAbsolutePath()
                    + "): dung bien moi truong va gia tri mac dinh trong application.yml.");
        } else {
            try {
                Map<String, Object> vars = parse(Files.readAllLines(file, StandardCharsets.UTF_8));
                environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, vars));
                log.info("Da nap " + vars.size() + " bien tu " + file.toAbsolutePath());
            } catch (IOException e) {
                log.warn("Khong doc duoc file " + file.toAbsolutePath() + ": " + e.getMessage());
            }
        }
        logMongoTarget(environment);
    }

    /** Ghi ro backend se ket noi toi dau (chi host, KHONG ghi tai khoan / mat khau trong URI). */
    private void logMongoTarget(ConfigurableEnvironment environment) {
        try {
            String uri = environment.getProperty("spring.data.mongodb.uri");
            if (uri == null || uri.isBlank()) return;
            ConnectionString cs = new ConnectionString(uri);
            log.info("MongoDB se ket noi toi: " + String.join(",", cs.getHosts())
                    + (cs.isSrvProtocol() ? " (mongodb+srv)" : "")
                    + ", database=" + cs.getDatabase());
        } catch (RuntimeException e) {
            log.warn("Mongo URI khong hop le (kiem tra MONGODB_URI / CONNECTION_STRING): "
                    + e.getClass().getSimpleName());
        }
    }

    /** {@code .env} o thu muc hien tai hoac thu muc cha; neu khong co thi o project con co pom.xml. */
    static Path find(Path workingDir) {
        Path start = workingDir.toAbsolutePath().normalize();
        Path dir = start;
        for (int i = 0; i <= MAX_LEVELS_UP && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve(ENV_FILE);
            if (Files.isRegularFile(candidate)) return candidate;
        }
        try (Stream<Path> children = Files.list(start)) {
            return children
                    .filter(Files::isDirectory)
                    .filter(d -> Files.isRegularFile(d.resolve("pom.xml")))
                    .map(d -> d.resolve(ENV_FILE))
                    .filter(Files::isRegularFile)
                    .sorted()
                    .findFirst()
                    .orElse(null);
        } catch (IOException | UncheckedIOException e) {
            return null;
        }
    }

    /**
     * Doc cac dong {@code KEY=value}: bo dong trong / dong chu thich ({@code #}), chap nhan tien to {@code export},
     * go dau nhay don / kep quanh gia tri, cat chu thich cuoi dong (" #...") o gia tri khong co nhay.
     * Dong khong hop le bi bo qua.
     */
    static Map<String, Object> parse(List<String> lines) {
        Map<String, Object> vars = new LinkedHashMap<>();
        boolean first = true;
        for (String raw : lines) {
            String line = raw;
            if (first && line.startsWith("﻿")) line = line.substring(1);   // BOM cua Notepad
            first = false;
            line = line.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("export ")) line = line.substring("export ".length()).strip();

            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).strip();
            if (!key.matches("[A-Za-z_][A-Za-z0-9_.]*")) continue;
            vars.put(key, unquote(line.substring(eq + 1).strip()));
        }
        return vars;
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char q = value.charAt(0);
            if ((q == '"' || q == '\'') && value.charAt(value.length() - 1) == q) {
                return value.substring(1, value.length() - 1);
            }
        }
        int comment = value.indexOf(" #");
        return comment >= 0 ? value.substring(0, comment).strip() : value;
    }
}
