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
package io.github.malonetalk.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** JDBC 驱动外部存储与 Maven 仓库配置。 */
@Data
@Component
@ConfigurationProperties(prefix = "jdbc-drivers")
public class JdbcDriverProperties {

    private Path directory = Path.of(".local", "jdbc-drivers");

    private List<Repository> repositories =
            new ArrayList<>(
                    List.of(
                            new Repository(
                                    "central", "https://repo.maven.apache.org/maven2", "", "")));

    /** 是否允许通过 Maven 安装或上传驱动包扩展运行时驱动；关闭时仅可使用配置的内置驱动。 */
    private boolean runtimeExtensionEnabled = true;

    @Valid private Upload upload = new Upload();

    @Valid private List<BuiltinDriver> builtins = new ArrayList<>();

    @Data
    public static class BuiltinDriver {
        private Integer id;
        private String name;
        private String driverClassName;
        private String groupId;
        private String artifactId;
        private String version;
        private String description;
    }

    @Data
    public static class Repository {
        private String id;
        private String url;
        private String username;
        private String password;

        public Repository() {}

        public Repository(String id, String url, String username, String password) {
            this.id = id;
            this.url = url;
            this.username = username;
            this.password = password;
        }
    }

    @Data
    public static class Upload {
        @Min(1)
        private int maxZipEntries = 500;

        @Min(1)
        private int maxJars = 200;

        @Min(1)
        private long maxUncompressedBytes = 512L * 1024 * 1024;
    }
}
