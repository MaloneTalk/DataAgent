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
package io.github.malonetalk.model.dto;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

@Builder
public record DatasourceDto(
        @NotBlank(message = "name 不能为空") @JsonPropertyDescription("数据源名称") String name,
        @JsonPropertyDescription("已安装的 JDBC 驱动 ID；MySQL 内置驱动可留空") Integer driverId,
        @JsonPropertyDescription("主机地址；SQLite 无需填写") String host,
        @JsonPropertyDescription("端口；SQLite 无需填写") Integer port,
        @JsonPropertyDescription("数据库名；SQLite 无需填写") String databaseName,
        @JsonPropertyDescription("PostgreSQL schema；留空使用默认 search_path") String schemaName,
        @JsonPropertyDescription("用户名") String username,
        @JsonPropertyDescription("密码；更新时留空表示保留原密码") String password,
        @JsonPropertyDescription("编辑时清除已保存的密码") Boolean clearPassword,
        @JsonPropertyDescription("连接 URL，编辑时留空保留原值。SQLite 和自定义驱动需要完整 URL") String connectionUrl,
        @JsonPropertyDescription("编辑时清除已保存的可选连接 URL，改用主机、端口和数据库名") Boolean clearConnectionUrl,
        @JsonPropertyDescription("数据源描述") String description) {}
