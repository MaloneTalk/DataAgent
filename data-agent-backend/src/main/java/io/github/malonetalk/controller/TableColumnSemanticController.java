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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.CliOperation;
import io.github.malonetalk.annotation.CliOperationParam;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.ColumnSemanticResponse;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.SemanticConverter;
import io.github.malonetalk.model.dto.BatchResetColumnSemanticRequest;
import io.github.malonetalk.model.dto.ColumnSemanticPageQuery;
import io.github.malonetalk.model.dto.ColumnSemanticUpdateRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.semantic.ColumnSemanticService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/semantic/tables/columns/{tableName}")
@RequiredArgsConstructor
public class TableColumnSemanticController {
    private final UserContextHolder users;

    private final ColumnSemanticService columnSemanticService;
    private final SemanticConverter semanticConverter;

    @CliOperation(
            name = "semantic.column.list",
            description = "分页读取指定表的列语义配置和物理字段信息。",
            readOnly = true)
    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_COLUMN_READ)
    public BatchQueryVo<ColumnSemanticResponse> findAllColumns(
            @PathVariable @NotBlank String tableName,
            @Valid @CliOperationParam ColumnSemanticPageQuery query) {
        var page =
                columnSemanticService.getColumnPage(
                        semanticConverter.toColumnPageBo(tableName, query), users.checkAndGet());
        return BatchQueryConverter.toVo(page);
    }

    @CliOperation(
            name = "semantic.column.update",
            description = "更新列说明、语义类型和可见性；写入前需用户确认。",
            constraints = {"语义类型：IDENTIFIER 标识、DIMENSION 维度、MEASURE 度量、TIME 时间、LOCATION 地点"},
            readOnly = false)
    @PutMapping
    @RequirePermission(PermissionEnum.SEMANTIC_COLUMN_UPDATE)
    public ScalarVo<Boolean> updateColumnSemantic(
            @PathVariable @NotBlank String tableName,
            @Valid @CliOperationParam @RequestBody ColumnSemanticUpdateRequest request) {
        columnSemanticService.updateColumnSemantic(tableName, request, users.checkAndGet());
        return new ScalarVo<>(true);
    }

    @DeleteMapping
    @RequirePermission(PermissionEnum.SEMANTIC_COLUMN_UPDATE)
    public ScalarVo<Boolean> resetColumnSemantic(
            @PathVariable @NotBlank String tableName,
            @RequestParam @NotNull @Min(1) Integer datasourceId,
            @RequestParam @NotBlank String columnName) {
        columnSemanticService.resetColumnSemantic(
                datasourceId, tableName, columnName, users.checkAndGet());
        return new ScalarVo<>(true);
    }

    @DeleteMapping("/batch")
    @RequirePermission(PermissionEnum.SEMANTIC_COLUMN_UPDATE)
    public ScalarVo<Integer> resetColumnSemantics(
            @PathVariable @NotBlank String tableName,
            @Valid @RequestBody BatchResetColumnSemanticRequest request) {
        return new ScalarVo<>(
                columnSemanticService.resetColumnSemantics(
                        request.datasourceId(),
                        tableName,
                        request.columnNames(),
                        users.checkAndGet()));
    }
}
