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
import io.github.malonetalk.model.bo.TableSemanticResponse;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.dto.BatchResetTableSemanticRequest;
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import io.github.malonetalk.model.dto.TableSemanticUpdateRequest;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.semantic.TableSemanticService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/semantic/tables")
@RequiredArgsConstructor
public class TableSemanticController {
    private final UserContextHolder users;

    private final TableSemanticService tableSemanticService;

    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_READ)
    public BatchQueryVo<TableSemanticResponse> findAllTables(@Valid TableSemanticPageQuery query) {
        return BatchQueryConverter.toVo(
                tableSemanticService.getTablePage(query, users.checkAndGet()));
    }

    @GetMapping("/names")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_READ)
    public ListVo<String> listTableNames(@RequestParam @NotNull @Min(1) Integer datasourceId) {
        return new ListVo<>(tableSemanticService.listTableNames(datasourceId, users.checkAndGet()));
    }

    @GetMapping("/domains")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_READ)
    public ListVo<String> listTableDomains(@RequestParam @NotNull @Min(1) Integer datasourceId) {
        return new ListVo<>(
                tableSemanticService.listAvailableDomains(datasourceId, users.checkAndGet()));
    }

    @PutMapping
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_UPDATE)
    public ScalarVo<Boolean> updateTableSemantic(
            @Valid @RequestBody TableSemanticUpdateRequest request) {
        tableSemanticService.updateTableSemantic(request, users.checkAndGet());
        return new ScalarVo<>(true);
    }

    @DeleteMapping
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_UPDATE)
    public ScalarVo<Boolean> resetTableSemantic(
            @RequestParam @NotNull @Min(1) Integer datasourceId,
            @RequestParam @NotBlank String tableName) {
        tableSemanticService.resetTableSemantic(datasourceId, tableName, users.checkAndGet());
        return new ScalarVo<>(true);
    }

    @DeleteMapping("/batch")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_UPDATE)
    public ScalarVo<Integer> resetTableSemantics(
            @Valid @RequestBody BatchResetTableSemanticRequest request) {
        return new ScalarVo<>(
                tableSemanticService.resetTableSemantics(
                        request.datasourceId(), request.tableNames(), users.checkAndGet()));
    }
}
