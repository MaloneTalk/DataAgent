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

    @GetMapping("/candidates")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_SYNC)
    public BatchQueryVo<PhysicalTableCandidateResponse> getPhysicalTableCandidates(
            @Valid PhysicalTableCandidatePageQuery query) {
        return BatchQueryConverter.toVo(semanticSyncService.getPhysicalTableCandidates(query));
    }

    @PostMapping
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_SYNC)
    public SyncTableSemanticsVo syncTables(@Valid @RequestBody SyncTableSemanticsRequest request) {
        return converter.toVo(semanticSyncService.syncTables(request));
    }

    @PostMapping("/physical-status")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_SYNC)
    public SyncTableSemanticsVo refreshPhysicalStatus(
            @Valid @RequestBody RefreshPhysicalStatusRequest request) {
        return converter.toVo(semanticSyncService.refreshPhysicalStatus(request));
    }
}
