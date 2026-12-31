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

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 管理外部驱动目录中的 jar 与描述文件，不读写业务数据库。 */
@Component
@RequiredArgsConstructor
public class JdbcDriverArtifactStore {

    private final JdbcDriverProperties properties;
    private final ObjectMapper objectMapper;

    public Path rootDirectory() {
        return properties.getDirectory().toAbsolutePath().normalize();
    }

    public Path prepareLibDirectory(Integer driverId) {
        Path lib = driverDirectory(driverId).resolve("lib");
        try {
            Files.createDirectories(lib);
            return lib;
        } catch (IOException e) {
            throw storageError("创建 JDBC 驱动目录失败", e);
        }
    }

    public Path driverDirectory(Integer driverId) {
        return rootDirectory().resolve(String.valueOf(driverId));
    }

    public Path uploadFilePath(Integer driverId, String extension) {
        Path directory = driverDirectory(driverId).resolve("upload");
        try {
            Files.createDirectories(directory);
            return directory.resolve("source." + extension);
        } catch (IOException e) {
            throw storageError("创建 JDBC 驱动上传目录失败", e);
        }
    }

    public void deleteUploadDirectory(Integer driverId) {
        deleteDirectory(driverDirectory(driverId).resolve("upload"));
    }

    public void writeDescriptor(
            Integer driverId, String driverClassName, List<String> jarFileNames) {
        Path file = driverDirectory(driverId).resolve("descriptor.json");
        try {
            Files.createDirectories(file.getParent());
            objectMapper.writeValue(
                    file.toFile(),
                    new JdbcDriverDescriptor(driverClassName, List.copyOf(jarFileNames)));
        } catch (IOException e) {
            throw storageError("写入 JDBC 驱动描述文件失败", e);
        }
    }

    public void deleteDescriptor(Integer driverId) {
        Path file = driverDirectory(driverId).resolve("descriptor.json");
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw storageError("删除 JDBC 驱动描述文件失败", e);
        }
    }

    public Optional<JdbcDriverDescriptor> readDescriptor(Integer driverId) {
        Path file = driverDirectory(driverId).resolve("descriptor.json");
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(file.toFile(), JdbcDriverDescriptor.class));
        } catch (IOException e) {
            throw storageError("读取 JDBC 驱动描述文件失败", e);
        }
    }

    /** 将已有驱动目录中的指定 jar 复制到新驱动目录，供同一 Maven 坐标的不同驱动类复用。 */
    public List<String> copyLibFiles(
            Integer sourceDriverId, Integer targetDriverId, List<String> fileNames) {
        Path sourceLib = driverDirectory(sourceDriverId).resolve("lib");
        Path targetLib = prepareLibDirectory(targetDriverId);
        List<String> copied = new ArrayList<>();
        try {
            for (String fileName : fileNames) {
                Path source = sourceLib.resolve(fileName);
                if (!Files.isRegularFile(source)) {
                    throw storageError("源 JDBC 驱动文件不存在：" + fileName, new IOException(fileName));
                }
                Files.copy(source, targetLib.resolve(fileName));
                copied.add(fileName);
            }
            return List.copyOf(copied);
        } catch (IOException e) {
            throw storageError("复制 JDBC 驱动文件失败", e);
        }
    }

    public void deleteDriverDirectory(Integer driverId) {
        deleteDirectory(driverDirectory(driverId));
    }

    private void deleteDirectory(Path directory) {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(this::deletePath);
        } catch (IOException e) {
            throw storageError("清理 JDBC 驱动目录失败", e);
        }
    }

    private void deletePath(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            throw storageError("清理 JDBC 驱动文件失败", e);
        }
    }

    private RuntimeException storageError(String message, IOException cause) {
        return BusinessErrorBuilder.forType(ErrorType.JDBC_DRIVER_STORAGE_FAILED)
                .message(message)
                .cause(cause)
                .toException();
    }
}
