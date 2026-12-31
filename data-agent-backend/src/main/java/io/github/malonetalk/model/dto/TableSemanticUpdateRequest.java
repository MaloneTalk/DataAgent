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
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Builder;

@Builder
public record TableSemanticUpdateRequest(
        @NotNull(message = "datasourceId 不能为空") @JsonPropertyDescription("数据源 ID")
                Integer datasourceId,
        @NotBlank(message = "tableName 不能为空") @JsonPropertyDescription("表名或普通视图名") String tableName,
        @JsonPropertyDescription("所属业务领域") String domain,
        @JsonPropertyDescription("表的业务语义描述") String tableDescription,
        @JsonPropertyDescription("数据粒度，说明一行代表什么业务实体或事件") String dataGranularity,
        @JsonPropertyDescription("管理员声明的业务唯一键字段；不创建数据库约束，也不自动校验数据唯一性")
                List<@NotBlank(message = "业务唯一键字段不能为空") String> businessKeyColumns,
        @NotNull(message = "isVisible 不能为空") @JsonPropertyDescription("是否对 AI 可见")
                Boolean isVisible) {}
