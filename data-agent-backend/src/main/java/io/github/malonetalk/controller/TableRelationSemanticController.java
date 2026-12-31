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
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.LogicalRelationConverter;
import io.github.malonetalk.model.dto.BatchDeleteLogicalTableRelationRequest;
import io.github.malonetalk.model.dto.BindLogicalTableRelationRequest;
import io.github.malonetalk.model.dto.RelationSemanticPageQuery;
import io.github.malonetalk.model.dto.UpdateLogicalTableRelationEnabledRequest;
import io.github.malonetalk.model.dto.UpdateLogicalTableRelationRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.LogicalTableRelationVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.semantic.RelationSemanticService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/semantic/tables/relations/{tableName}")
@RequiredArgsConstructor
public class TableRelationSemanticController {
    private final UserContextHolder users;

    private final RelationSemanticService relationSemanticService;
    private final LogicalRelationConverter converter;

    @CliOperation(
            name = "semantic.relation.list",
            description = "分页读取指定源表的逻辑外键关系和启用状态。",
            readOnly = true)
    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_READ)
    public BatchQueryVo<LogicalTableRelationVo> listByTable(
            @PathVariable @NotBlank String tableName,
            @Valid @CliOperationParam RelationSemanticPageQuery query) {
        var page =
                relationSemanticService.getRelationPage(
                        converter.toRelationPageBo(tableName, query), users.checkAndGet());
        return BatchQueryConverter.toVo(page, converter::toVo);
    }

    @CliOperation(
            name = "semantic.relation.create",
            description = "为源表创建逻辑外键关系并执行关系校验；写入前需用户确认。",
            constraints = {"逻辑外键说明可 join 的字段，即使数据库没有真实外键", "源表和目标表不能相同，源列与目标列数量必须一致并按位置配对"},
            readOnly = false)
    @PostMapping
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_CREATE)
    public LogicalTableRelationVo create(
            @PathVariable @NotBlank String tableName,
            @Valid @CliOperationParam @RequestBody BindLogicalTableRelationRequest request) {
        return converter.toVo(
                relationSemanticService.createRelationSemantic(
                        tableName, request, users.checkAndGet()));
    }

    @CliOperation(
            name = "semantic.relation.update",
            description = "更新指定逻辑外键关系的字段配对、类型、说明或启用状态；写入前需用户确认。",
            constraints = {"源表和目标表不能相同，源列与目标列数量必须一致并按位置配对"},
            readOnly = false)
    @PutMapping
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_UPDATE)
    public LogicalTableRelationVo update(
            @PathVariable @NotBlank String tableName,
            @Valid @CliOperationParam @RequestBody UpdateLogicalTableRelationRequest request) {
        return converter.toVo(
                relationSemanticService.updateRelationSemantic(
                        tableName, request, users.checkAndGet()));
    }

    @CliOperation(
            name = "semantic.relation.setEnabled",
            description = "启用或停用指定逻辑外键关系；写入前需用户确认。",
            constraints = {"启用前会重新校验关系完整性"},
            readOnly = false)
    @PutMapping("/enabled")
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_UPDATE)
    public ScalarVo<Boolean> updateEnabled(
            @PathVariable @NotBlank String tableName,
            @Valid @CliOperationParam @RequestBody
                    UpdateLogicalTableRelationEnabledRequest request) {
        return new ScalarVo<>(
                relationSemanticService.updateRelationSemanticEnabled(
                        tableName, request, users.checkAndGet()));
    }

    @DeleteMapping("/{relationId}")
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_DELETE)
    public ScalarVo<Boolean> delete(
            @PathVariable @NotBlank String tableName,
            @PathVariable @NotNull @Min(1) Integer relationId,
            @RequestParam @NotNull @Min(1) Integer datasourceId) {
        return new ScalarVo<>(
                relationSemanticService.deleteRelationSemantic(
                        datasourceId, tableName, relationId, users.checkAndGet()));
    }

    @DeleteMapping("/batch")
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_DELETE)
    public ScalarVo<Integer> deleteBatch(
            @PathVariable @NotBlank String tableName,
            @Valid @RequestBody BatchDeleteLogicalTableRelationRequest request) {
        return new ScalarVo<>(
                relationSemanticService.deleteRelationSemantics(
                        request.datasourceId(),
                        tableName,
                        request.relationIds(),
                        users.checkAndGet()));
    }
}
