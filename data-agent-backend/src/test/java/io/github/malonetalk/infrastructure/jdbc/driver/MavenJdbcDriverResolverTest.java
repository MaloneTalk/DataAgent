/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.infrastructure.jdbc.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MavenJdbcDriverResolverTest {

    @Test
    void rejectsInvalidAndSnapshotCoordinates(@TempDir Path tempDir) {
        MavenJdbcDriverResolver resolver =
                new MavenJdbcDriverResolver(properties(tempDir, List.of()));

        for (String coordinates :
                List.of(
                        "org.postgresql:postgresql",
                        "org.postgresql:postgresql:42.7.10:extra",
                        "org.postgresql:postgresql:42.7.10-SNAPSHOT",
                        "org.postgresql:postgresql:[42.7.10,)")) {
            BusinessException ex =
                    assertThrows(
                            BusinessException.class,
                            () -> resolver.resolve(coordinates, tempDir.resolve("lib")));
            assertEquals(ErrorCode.JDBC_DRIVER_COORDINATES_INVALID, ex.getErrorCode());
        }
    }

    @Test
    void resolvesTransitiveRuntimeDependenciesAndSkipsOptional(@TempDir Path tempDir)
            throws Exception {
        Path repository = tempDir.resolve("repo");
        Files.createDirectories(repository);
        writeArtifact(
                repository,
                "test.group",
                "fake-driver",
                "1.0.0",
                """
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                  <modelVersion>4.0.0</modelVersion>
                  <groupId>test.group</groupId>
                  <artifactId>fake-driver</artifactId>
                  <version>1.0.0</version>
                  <profiles>
                    <profile>
                      <id>jdk17</id>
                      <activation><jdk>[17,)</jdk></activation>
                    </profile>
                  </profiles>
                  <dependencies>
                    <dependency>
                      <groupId>test.dep</groupId>
                      <artifactId>required-dep</artifactId>
                      <version>1.0.0</version>
                    </dependency>
                    <dependency>
                      <groupId>test.dep</groupId>
                      <artifactId>optional-dep</artifactId>
                      <version>1.0.0</version>
                      <optional>true</optional>
                    </dependency>
                    <dependency>
                      <groupId>test.dep</groupId>
                      <artifactId>test-dep</artifactId>
                      <version>1.0.0</version>
                      <scope>test</scope>
                    </dependency>
                  </dependencies>
                </project>
                """);
        writeArtifact(
                repository,
                "test.dep",
                "required-dep",
                "1.0.0",
                minimalPom("test.dep", "required-dep"));
        writeArtifact(
                repository,
                "test.dep",
                "optional-dep",
                "1.0.0",
                minimalPom("test.dep", "optional-dep"));
        writeArtifact(
                repository, "test.dep", "test-dep", "1.0.0", minimalPom("test.dep", "test-dep"));
        Path lib = tempDir.resolve("lib");
        JdbcDriverProperties properties =
                properties(
                        tempDir,
                        List.of(
                                new JdbcDriverProperties.Repository(
                                        "local", repository.toUri().toString(), "", "")));

        var resolution =
                new MavenJdbcDriverResolver(properties)
                        .resolve("test.group:fake-driver:1.0.0", lib);

        Set<String> artifactIds =
                resolution.artifacts().stream()
                        .map(artifact -> artifact.artifactId())
                        .collect(Collectors.toSet());
        assertEquals(Set.of("fake-driver", "required-dep"), artifactIds);
        assertTrue(resolution.repositoryUrl().startsWith("file:"));
        for (var artifact : resolution.artifacts()) {
            assertTrue(Files.isRegularFile(lib.resolve(artifact.fileName())));
            assertFalse(artifact.sha256().isBlank());
        }
    }

    @Test
    void classifiesMissingArtifactWithDedicatedErrorCode(@TempDir Path tempDir) throws Exception {
        Path repository = tempDir.resolve("repo");
        Files.createDirectories(repository);
        JdbcDriverProperties properties =
                properties(
                        tempDir,
                        List.of(
                                new JdbcDriverProperties.Repository(
                                        "local", repository.toUri().toString(), "", "")));

        BusinessException ex =
                assertThrows(
                        BusinessException.class,
                        () ->
                                new MavenJdbcDriverResolver(properties)
                                        .resolve(
                                                "test.group:missing-driver:1.0.0",
                                                tempDir.resolve("lib")));

        assertEquals(ErrorCode.JDBC_DRIVER_ARTIFACT_NOT_FOUND, ex.getErrorCode());
    }

    private JdbcDriverProperties properties(
            Path tempDir, List<JdbcDriverProperties.Repository> repositories) {
        JdbcDriverProperties properties = new JdbcDriverProperties();
        properties.setDirectory(tempDir.resolve("drivers"));
        if (!repositories.isEmpty()) {
            properties.setRepositories(new java.util.ArrayList<>(repositories));
        }
        return properties;
    }

    private String minimalPom(String groupId, String artifactId) {
        return """
        <project xmlns="http://maven.apache.org/POM/4.0.0">
          <modelVersion>4.0.0</modelVersion>
          <groupId>%s</groupId>
          <artifactId>%s</artifactId>
          <version>1.0.0</version>
        </project>
        """
                .formatted(groupId, artifactId);
    }

    private void writeArtifact(
            Path repository, String groupId, String artifactId, String version, String pom)
            throws IOException {
        Path directory =
                repository.resolve(groupId.replace('.', '/')).resolve(artifactId).resolve(version);
        Files.createDirectories(directory);
        Path pomFile = directory.resolve(artifactId + "-" + version + ".pom");
        writeWithChecksum(pomFile, pom.getBytes(StandardCharsets.UTF_8));
        Path jar = directory.resolve(artifactId + "-" + version + ".jar");
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
        try (var output = new java.util.jar.JarOutputStream(Files.newOutputStream(jar))) {
            for (var entry : entries.entrySet()) {
                output.putNextEntry(new java.util.jar.JarEntry(entry.getKey()));
                output.write(entry.getValue());
                output.closeEntry();
            }
        }
        writeWithChecksum(jar, Files.readAllBytes(jar));
    }

    private void writeWithChecksum(Path file, byte[] content) throws IOException {
        Files.write(file, content);
        try {
            String sha1 =
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(content));
            Files.writeString(Path.of(file + ".sha1"), sha1);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
