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
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 解压上传的 JDBC 驱动 jar/zip 到驱动 lib 目录，并校验 jar 完整性。 */
@Component
@RequiredArgsConstructor
public class JdbcDriverUploadExtractor {

    private final JdbcDriverProperties properties;

    public List<JdbcDriverArtifactBo> extract(
            Path uploadFile, String originalFileName, Path libDirectory) {
        String boundary = originalFileName == null ? "" : originalFileName.toLowerCase(Locale.ROOT);
        try {
            if (boundary.endsWith(".jar")) {
                String fileName = safeJarName(originalFileName, Set.of());
                return List.of(copyJar(uploadFile, libDirectory.resolve(fileName), fileName));
            }
            if (boundary.endsWith(".zip")) {
                return extractZip(uploadFile, libDirectory);
            }
        } catch (IOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                    .message("读取上传的 JDBC 驱动包失败")
                    .cause(e)
                    .toException();
        }
        throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                .message("仅支持上传 .jar 或 .zip 格式的 JDBC 驱动包")
                .toException();
    }

    private List<JdbcDriverArtifactBo> extractZip(Path uploadFile, Path libDirectory)
            throws IOException {
        List<JdbcDriverArtifactBo> artifacts = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        int entryCount = 0;
        long totalBytes = 0;
        try (InputStream input = Files.newInputStream(uploadFile);
                ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > properties.getUpload().getMaxZipEntries()) {
                    throw invalid(
                            "驱动 zip 包含过多文件，最多允许 "
                                    + properties.getUpload().getMaxZipEntries()
                                    + " 个条目");
                }
                if (entry.isDirectory()) {
                    continue;
                }
                String normalizedName = entry.getName().replace('\\', '/');
                if (normalizedName.startsWith("__MACOSX/")
                        || !normalizedName.toLowerCase(Locale.ROOT).endsWith(".jar")) {
                    continue;
                }
                if (artifacts.size() >= properties.getUpload().getMaxJars()) {
                    throw invalid(
                            "驱动 zip 中 jar 数量超过限制，最多允许 "
                                    + properties.getUpload().getMaxJars()
                                    + " 个");
                }
                String fileName = safeJarName(normalizedName, usedNames);
                usedNames.add(fileName);
                Path target = libDirectory.resolve(fileName);
                long copied =
                        copyLimited(
                                zip,
                                target,
                                properties.getUpload().getMaxUncompressedBytes() - totalBytes);
                totalBytes += copied;
                validateJar(target);
                artifacts.add(describeJar(target, fileName));
            }
        }
        if (artifacts.isEmpty()) {
            throw invalid("上传的 zip 中未找到任何 .jar 文件");
        }
        return List.copyOf(artifacts);
    }

    private JdbcDriverArtifactBo copyJar(Path source, Path target, String fileName)
            throws IOException {
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        validateJar(target);
        return describeJar(target, fileName);
    }

    private long copyLimited(InputStream input, Path target, long remainingBudget)
            throws IOException {
        if (remainingBudget <= 0) {
            throw invalid("驱动 zip 解压后体积超过限制");
        }
        long count = 0;
        try (OutputStream output = Files.newOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) {
                count += length;
                if (count > remainingBudget) {
                    throw invalid("驱动 zip 解压后体积超过限制");
                }
                output.write(buffer, 0, length);
            }
        }
        return count;
    }

    private void validateJar(Path jar) {
        try (JarFile ignored = new JarFile(jar.toFile())) {
            // 打开 jar 校验 zip 结构。
        } catch (IOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                    .message("上传的文件不是有效的 jar 文件")
                    .cause(e)
                    .toException();
        }
    }

    private JdbcDriverArtifactBo describeJar(Path jar, String fileName) throws IOException {
        return new JdbcDriverArtifactBo(
                null, null, null, null, "jar", fileName, sha256(jar), Files.size(jar));
    }

    private String safeJarName(String original, Set<String> usedNames) {
        String name = original.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.isBlank()) {
            name = "driver.jar";
        }
        if (name.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            name = name.substring(0, name.length() - 4) + ".jar";
        } else {
            name = name + ".jar";
        }
        String candidate = name;
        int suffix = 2;
        while (usedNames.contains(candidate)) {
            int dot = name.lastIndexOf('.');
            candidate = (dot > 0 ? name.substring(0, dot) : name) + "-" + suffix++ + ".jar";
        }
        return candidate;
    }

    private String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file);
                    DigestInputStream stream = new DigestInputStream(input, digest)) {
                stream.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private RuntimeException invalid(String message) {
        return BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_INVALID)
                .message(message)
                .toException();
    }
}
