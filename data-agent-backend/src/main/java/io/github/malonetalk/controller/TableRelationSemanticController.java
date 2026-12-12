/*
 * Copyright (C) 2026 github.com/MaloneTalk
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

    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_READ)
    public BatchQueryVo<LogicalTableRelationVo> listByTable(
            @PathVariable @NotBlank String tableName, @Valid RelationSemanticPageQuery query) {
        var page =
                relationSemanticService.getRelationPage(
                        new RelationSemanticPageQuery(
                                query.datasourceId(),
                                tableName,
                                query.page(),
                                query.pageSize(),
                                query.keyword(),
                                query.enabled(),
                                query.sortOrder()),
                        users.checkAndGet());
        return BatchQueryConverter.toVo(page, converter::toVo);
    }

    @PostMapping
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_CREATE)
    public LogicalTableRelationVo create(
            @PathVariable @NotBlank String tableName,
            @Valid @RequestBody BindLogicalTableRelationRequest request) {
        return converter.toVo(
                relationSemanticService.createRelationSemantic(
                        tableName, request, users.checkAndGet()));
    }

    @PutMapping
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_UPDATE)
    public LogicalTableRelationVo update(
            @PathVariable @NotBlank String tableName,
            @Valid @RequestBody UpdateLogicalTableRelationRequest request) {
        return converter.toVo(
                relationSemanticService.updateRelationSemantic(
                        tableName, request, users.checkAndGet()));
    }

    @PutMapping("/enabled")
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_UPDATE)
    public ScalarVo<Boolean> updateEnabled(
            @PathVariable @NotBlank String tableName,
            @Valid @RequestBody UpdateLogicalTableRelationEnabledRequest request) {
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
