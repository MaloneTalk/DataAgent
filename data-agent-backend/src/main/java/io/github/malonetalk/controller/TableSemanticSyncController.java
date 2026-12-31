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
import io.github.malonetalk.model.bo.PhysicalTableCandidateResponse;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.converter.SemanticSyncConverter;
import io.github.malonetalk.model.dto.PhysicalTableCandidatePageQuery;
import io.github.malonetalk.model.dto.RefreshPhysicalStatusRequest;
import io.github.malonetalk.model.dto.SyncTableSemanticsRequest;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.SyncTableSemanticsVo;
import io.github.malonetalk.service.semantic.SemanticSyncService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/semantic/tables/sync")
@RequiredArgsConstructor
public class TableSemanticSyncController {

    private final SemanticSyncService semanticSyncService;
    private final SemanticSyncConverter converter;

    @CliOperation(
            name = "semantic.sync.candidates",
            description = "分页读取数据源中尚未同步或可刷新的物理表/视图候选及字段概览。",
            readOnly = true)
    @GetMapping("/candidates")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_SYNC)
    public BatchQueryVo<PhysicalTableCandidateResponse> getPhysicalTableCandidates(
            @Valid @CliOperationParam PhysicalTableCandidatePageQuery query) {
        return BatchQueryConverter.toVo(semanticSyncService.getPhysicalTableCandidates(query));
    }

    @CliOperation(
            name = "semantic.sync.tables",
            description = "将选中的物理表/视图同步为语义表并刷新字段元数据；属于写操作，执行前需用户确认。",
            constraints = {"已存在对象会更新，缺失项会被标记"},
            readOnly = false)
    @PostMapping
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_SYNC)
    public SyncTableSemanticsVo syncTables(
            @Valid @CliOperationParam @RequestBody SyncTableSemanticsRequest request) {
        return converter.toVo(semanticSyncService.syncTables(request));
    }

    @CliOperation(
            name = "semantic.sync.refreshPhysicalStatus",
            description = "刷新数据源中已同步表/视图的物理存在状态；属于写操作，执行前需用户确认。",
            readOnly = false)
    @PostMapping("/physical-status")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_SYNC)
    public SyncTableSemanticsVo refreshPhysicalStatus(
            @Valid @CliOperationParam @RequestBody RefreshPhysicalStatusRequest request) {
        return converter.toVo(semanticSyncService.refreshPhysicalStatus(request));
    }
}
