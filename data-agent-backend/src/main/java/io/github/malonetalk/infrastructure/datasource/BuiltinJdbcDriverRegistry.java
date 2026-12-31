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
package io.github.malonetalk.infrastructure.datasource;

import io.github.malonetalk.model.bo.BuiltinJdbcDriverBo;
import io.github.malonetalk.properties.JdbcDriverProperties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 从应用配置读取内置 JDBC 驱动列表；内置驱动使用固定负数 ID，避免与数据库自增 ID 冲突。 */
@Component
@RequiredArgsConstructor
public class BuiltinJdbcDriverRegistry {

    private final JdbcDriverProperties properties;
    private volatile List<BuiltinJdbcDriverBo> builtins;

    public List<BuiltinJdbcDriverBo> findAll() {
        List<BuiltinJdbcDriverBo> current = builtins;
        if (current == null) {
            synchronized (this) {
                current = builtins;
                if (current == null) {
                    current = load();
                    builtins = current;
                }
            }
        }
        return current;
    }

    public Optional<BuiltinJdbcDriverBo> findById(Integer id) {
        if (id == null) {
            return Optional.empty();
        }
        return findAll().stream().filter(driver -> id.equals(driver.id())).findFirst();
    }

    public boolean isBuiltinId(Integer id) {
        return findById(id).isPresent();
    }

    public List<BuiltinJdbcDriverBo> findByCoordinates(
            String groupId, String artifactId, String version) {
        return findAll().stream()
                .filter(
                        driver ->
                                equals(driver.groupId(), groupId)
                                        && equals(driver.artifactId(), artifactId)
                                        && equals(driver.version(), version))
                .toList();
    }

    public Optional<BuiltinJdbcDriverBo> findByTemplate(DataSourceType type) {
        if (type == null || type == DataSourceType.CUSTOM) {
            return Optional.empty();
        }
        return findAll().stream()
                .filter(driver -> type.getCode().equals(driver.templateCode()))
                .findFirst();
    }

    private List<BuiltinJdbcDriverBo> load() {
        List<JdbcDriverProperties.BuiltinDriver> configured = properties.getBuiltins();
        if (configured == null || configured.isEmpty()) {
            return List.of();
        }
        Set<Integer> ids = new HashSet<>();
        List<BuiltinJdbcDriverBo> result = new ArrayList<>();
        for (JdbcDriverProperties.BuiltinDriver item : configured) {
            validate(item);
            if (!ids.add(item.getId())) {
                throw invalidConfig("内置 JDBC 驱动 ID 不能重复：" + item.getId());
            }
            result.add(
                    new BuiltinJdbcDriverBo(
                            item.getId(),
                            item.getName().trim(),
                            item.getGroupId().trim(),
                            item.getArtifactId().trim(),
                            item.getVersion().trim(),
                            item.getDriverClassName().trim(),
                            item.getDescription(),
                            DataSourceType.fromDriverClassName(item.getDriverClassName())
                                    .getCode()));
        }
        return List.copyOf(result);
    }

    private void validate(JdbcDriverProperties.BuiltinDriver item) {
        if (item == null || item.getId() == null || item.getId() >= 0) {
            throw invalidConfig("内置 JDBC 驱动 ID 必须为负数");
        }
        if (blank(item.getName())) {
            throw invalidConfig("内置 JDBC 驱动名称不能为空");
        }
        if (blank(item.getDriverClassName())) {
            throw invalidConfig("内置 JDBC 驱动类不能为空");
        }
        if (blank(item.getGroupId()) || blank(item.getArtifactId()) || blank(item.getVersion())) {
            throw invalidConfig("内置 JDBC 驱动 Maven 坐标不能为空");
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private boolean equals(String left, String right) {
        return left != null && left.equals(right);
    }

    private IllegalStateException invalidConfig(String message) {
        return new IllegalStateException("jdbc-drivers.builtins 配置无效：" + message);
    }
}
