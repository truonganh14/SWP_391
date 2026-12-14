package com.dineaura.menu;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * WF3-11: Verifies strict 4-layer architecture inside com.dineaura.menu (no layer skipping).
 */
class MenuArchitectureLayeringTest {
    private static final Path MENU_ROOT = Path.of("src/main/java/com/dineaura/menu");

    @Test
    void controllersNeverAccessRepositoriesOrMongoTemplateDirectly() throws IOException {
        for (Path file : listJavaFiles(MENU_ROOT.resolve("controller"))) {
            String src = Files.readString(file);
            assertThat(src).as("Controller %s must not reference Repository or service impl", file.getFileName())
                    .doesNotContain("Repository")
                    .doesNotContain("MongoTemplate")
                    .doesNotContain("com.dineaura.menu.service.impl");
        }
    }

    @Test
    void dtosHaveZeroDependenciesOnControllersServicesOrRepositories() throws IOException {
        for (Path file : listJavaFiles(MENU_ROOT.resolve("dto"))) {
            String src = Files.readString(file);
            assertThat(src).as("DTO %s must stay pure", file.getFileName())
                    .doesNotContain("com.dineaura.menu.controller")
                    .doesNotContain("com.dineaura.menu.service")
                    .doesNotContain("com.dineaura.menu.repository");
        }
    }

    @Test
    void servicesAndRepositoriesNeverDependOnControllers() throws IOException {
        for (Path file : listJavaFiles(MENU_ROOT.resolve("service"))) {
            String src = Files.readString(file);
            assertThat(src).as("Service %s must not depend on controller layer", file.getFileName())
                    .doesNotContain("com.dineaura.menu.controller");
        }
        for (Path file : listJavaFiles(MENU_ROOT.resolve("repository"))) {
            String src = Files.readString(file);
            assertThat(src).as("Repository %s must not depend on service or controller layer", file.getFileName())
                    .doesNotContain("com.dineaura.menu.controller")
                    .doesNotContain("com.dineaura.menu.service");
        }
    }

    @Test
    void serviceImplementationsDependOnAbstractionsNotOtherImpls() throws IOException {
        List<Path> implFiles = listJavaFiles(MENU_ROOT.resolve("service/impl"));
        List<String> implClassNames = implFiles.stream()
                .map(p -> p.getFileName().toString().replace(".java", ""))
                .toList();
        for (Path file : implFiles) {
            String ownName = file.getFileName().toString().replace(".java", "");
            String src = Files.readString(file);
            for (String other : implClassNames) {
                if (!other.equals(ownName)) {
                    assertThat(src)
                            .as("Service impl %s must depend on interface rather than concrete %s (DIP)", ownName, other)
                            .doesNotContain(other);
                }
            }
        }
    }

    private static List<Path> listJavaFiles(Path dir) throws IOException {
        assertThat(Files.isDirectory(dir)).isTrue();
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(p -> p.toString().endsWith(".java")).toList();
        }
    }
}
