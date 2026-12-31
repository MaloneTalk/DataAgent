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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.JdbcDriverArtifactBo;
import io.github.malonetalk.model.bo.JdbcDriverResolutionBo;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.Authentication;
import org.eclipse.aether.repository.LocalRepository;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.DependencyRequest;
import org.eclipse.aether.resolution.DependencyResolutionException;
import org.eclipse.aether.resolution.DependencyResult;
import org.eclipse.aether.supplier.RepositorySystemSupplier;
import org.eclipse.aether.transfer.ArtifactNotFoundException;
import org.eclipse.aether.transfer.MetadataNotFoundException;
import org.eclipse.aether.util.filter.DependencyFilterUtils;
import org.eclipse.aether.util.graph.selector.AndDependencySelector;
import org.eclipse.aether.util.graph.selector.ExclusionDependencySelector;
import org.eclipse.aether.util.graph.selector.ScopeDependencySelector;
import org.eclipse.aether.util.graph.transformer.ChainedDependencyGraphTransformer;
import org.eclipse.aether.util.graph.transformer.ConflictIdSorter;
import org.eclipse.aether.util.graph.transformer.ConflictMarker;
import org.eclipse.aether.util.graph.transformer.ConflictResolver;
import org.eclipse.aether.util.graph.transformer.JavaScopeDeriver;
import org.eclipse.aether.util.graph.transformer.JavaScopeSelector;
import org.eclipse.aether.util.graph.transformer.NearestVersionSelector;
import org.eclipse.aether.util.graph.transformer.SimpleOptionalitySelector;
import org.eclipse.aether.util.repository.AuthenticationBuilder;
import org.springframework.stereotype.Component;

/** 使用 Maven Resolver 解析驱动坐标并下载完整运行时依赖到目标目录。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MavenJdbcDriverResolver {

    private final JdbcDriverProperties properties;
    private final RepositorySystem repositorySystem = new RepositorySystemSupplier().get();

    public JdbcDriverResolutionBo resolve(String coordinates, Path targetDirectory) {
        String[] parts = parseCoordinates(coordinates);
        String groupId = parts[0];
        String artifactId = parts[1];
        String version = parts[2];
        if (version.endsWith("SNAPSHOT")
                || version.contains("[")
                || version.contains("]")
                || version.contains("(")
                || version.contains(")")
                || version.contains(",")) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_COORDINATES_INVALID)
                    .message("仅支持精确的 Maven 版本，不支持版本范围或 SNAPSHOT")
                    .toException();
        }
        List<RemoteRepository> repositories = remoteRepositories();
        if (repositories.isEmpty()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_RESOLVE_FAILED)
                    .message("未配置可用的 Maven 仓库")
                    .toException();
        }
        Path localRepository = createTempDirectory();
        try {
            RepositorySystemSession session = newSession(localRepository);
            CollectRequest collect =
                    new CollectRequest(
                            new Dependency(
                                    new org.eclipse.aether.artifact.DefaultArtifact(
                                            groupId, artifactId, "", "jar", version),
                                    "runtime"),
                            repositories);
            DependencyRequest request =
                    new DependencyRequest(
                            collect, DependencyFilterUtils.classpathFilter("runtime"));
            DependencyResult result = repositorySystem.resolveDependencies(session, request);
            List<JdbcDriverArtifactBo> artifacts = copyArtifacts(result, targetDirectory);
            if (artifacts.isEmpty()) {
                throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                        .message("Maven 坐标未解析出任何 jar 文件")
                        .toException();
            }
            log.info(
                    "Resolved JDBC driver artifacts: coordinates={}, artifacts={}",
                    coordinates,
                    artifacts.size());
            return new JdbcDriverResolutionBo(repositories.get(0).getUrl(), artifacts);
        } catch (DependencyResolutionException e) {
            if (containsNotFound(e)) {
                throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_ARTIFACT_NOT_FOUND)
                        .message("Maven 仓库中未找到坐标 " + coordinates + " 或其依赖")
                        .cause(e)
                        .toException();
            }
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_RESOLVE_FAILED)
                    .message("访问 Maven 仓库或解析 JDBC 驱动失败，请检查仓库网络后重试")
                    .cause(e)
                    .toException();
        } catch (IOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_STORAGE_FAILED)
                    .message("保存 JDBC 驱动文件失败")
                    .cause(e)
                    .toException();
        } finally {
            deleteRecursively(localRepository);
        }
    }

    private String[] parseCoordinates(String coordinates) {
        String[] parts = coordinates == null ? new String[0] : coordinates.trim().split(":");
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_COORDINATES_INVALID)
                    .message("Maven 坐标格式应为 groupId:artifactId:version")
                    .toException();
        }
        return parts;
    }

    private List<RemoteRepository> remoteRepositories() {
        List<RemoteRepository> result = new ArrayList<>();
        for (JdbcDriverProperties.Repository repository : properties.getRepositories()) {
            if (repository.getUrl() == null || repository.getUrl().isBlank()) {
                continue;
            }
            RemoteRepository.Builder builder =
                    new RemoteRepository.Builder(
                            repository.getId() == null || repository.getId().isBlank()
                                    ? "repository-" + result.size()
                                    : repository.getId(),
                            "default",
                            repository.getUrl().trim());
            if (repository.getUsername() != null && !repository.getUsername().isBlank()) {
                Authentication authentication =
                        new AuthenticationBuilder()
                                .addUsername(repository.getUsername())
                                .addPassword(
                                        repository.getPassword() == null
                                                ? ""
                                                : repository.getPassword())
                                .build();
                builder.setAuthentication(authentication);
            }
            result.add(builder.build());
        }
        return result;
    }

    private RepositorySystemSession newSession(Path localRepository) {
        org.eclipse.aether.DefaultRepositorySystemSession session =
                new org.eclipse.aether.DefaultRepositorySystemSession();
        // Maven Model Builder 解析带 <jdk> 激活条件的 POM 时需要读取 java.version 等系统属性。
        session.setSystemProperties(System.getProperties());
        session.setOffline(false);
        session.setChecksumPolicy(
                org.eclipse.aether.repository.RepositoryPolicy.CHECKSUM_POLICY_FAIL);
        session.setUpdatePolicy(org.eclipse.aether.repository.RepositoryPolicy.UPDATE_POLICY_DAILY);
        session.setLocalRepositoryManager(
                repositorySystem.newLocalRepositoryManager(
                        session, new LocalRepository(localRepository.toFile())));
        session.setDependencySelector(
                new AndDependencySelector(
                        new ScopeDependencySelector("test", "provided"),
                        new ExcludeOptionalDependencySelector(),
                        new ExclusionDependencySelector()));
        session.setDependencyGraphTransformer(
                new ChainedDependencyGraphTransformer(
                        new ConflictMarker(),
                        new ConflictIdSorter(),
                        new ConflictResolver(
                                new NearestVersionSelector(),
                                new JavaScopeSelector(),
                                new SimpleOptionalitySelector(),
                                new JavaScopeDeriver())));
        return session;
    }

    private List<JdbcDriverArtifactBo> copyArtifacts(DependencyResult result, Path targetDirectory)
            throws IOException {
        Files.createDirectories(targetDirectory);
        Map<String, JdbcDriverArtifactBo> artifacts = new LinkedHashMap<>();
        for (var artifactResult : result.getArtifactResults()) {
            if (!artifactResult.isResolved()) {
                continue;
            }
            Artifact artifact = artifactResult.getArtifact();
            File file = artifact.getFile();
            if (file == null || !file.isFile()) {
                continue;
            }
            String fileName = uniqueFileName(artifact, artifacts);
            Path target = targetDirectory.resolve(fileName);
            Files.copy(file.toPath(), target);
            String sha256 = sha256(target);
            artifacts.put(
                    fileName,
                    new JdbcDriverArtifactBo(
                            artifact.getGroupId(),
                            artifact.getArtifactId(),
                            artifact.getVersion(),
                            blankToNull(artifact.getClassifier()),
                            artifact.getExtension(),
                            fileName,
                            sha256,
                            Files.size(target)));
        }
        return List.copyOf(artifacts.values());
    }

    private String uniqueFileName(Artifact artifact, Map<String, JdbcDriverArtifactBo> existing) {
        String classifier =
                artifact.getClassifier() == null || artifact.getClassifier().isBlank()
                        ? ""
                        : "-" + artifact.getClassifier();
        String base =
                artifact.getArtifactId()
                        + "-"
                        + artifact.getVersion()
                        + classifier
                        + "."
                        + artifact.getExtension();
        String sanitized = base.replaceAll("[^A-Za-z0-9._-]", "_");
        String candidate = sanitized;
        int suffix = 2;
        while (existing.containsKey(candidate)) {
            candidate = suffix++ + "-" + sanitized;
        }
        return candidate;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file);
                    DigestInputStream stream = new DigestInputStream(input, digest)) {
                stream.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private Path createTempDirectory() {
        try {
            return Files.createTempDirectory("data-agent-maven-");
        } catch (IOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_STORAGE_FAILED)
                    .message("创建 Maven 临时目录失败")
                    .cause(e)
                    .toException();
        }
    }

    private void deleteRecursively(Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (var paths = Files.walk(directory)) {
            paths.sorted(java.util.Comparator.reverseOrder())
                    .forEach(
                            path -> {
                                try {
                                    Files.deleteIfExists(path);
                                } catch (IOException ignored) {
                                    // 临时目录清理失败不覆盖主流程结果。
                                }
                            });
        } catch (IOException ignored) {
            // 临时目录清理失败不覆盖主流程结果。
        }
    }

    /** 驱动作为根工件时同样排除其 POM 声明的 optional 依赖，避免带入 Azure/JNA 等可选适配。 */
    private static final class ExcludeOptionalDependencySelector
            implements org.eclipse.aether.collection.DependencySelector {

        @Override
        public boolean selectDependency(org.eclipse.aether.graph.Dependency dependency) {
            return !dependency.isOptional();
        }

        @Override
        public org.eclipse.aether.collection.DependencySelector deriveChildSelector(
                org.eclipse.aether.collection.DependencyCollectionContext context) {
            return this;
        }
    }

    private static boolean containsNotFound(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof ArtifactNotFoundException
                    || current instanceof MetadataNotFoundException) {
                return true;
            }
        }
        return false;
    }
}
