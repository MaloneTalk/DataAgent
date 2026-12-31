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
import io.github.malonetalk.model.bo.TableSemanticResponse;
import io.github.malonetalk.model.converter.BatchQueryConverter;
import io.github.malonetalk.model.dto.BatchResetTableSemanticRequest;
import io.github.malonetalk.model.dto.DatasourceIdQuery;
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

    @CliOperation(
            name = "semantic.table.list",
            description = "分页读取已同步表的语义配置，包括领域、说明、粒度、业务键和可见性。",
            readOnly = true)
    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_READ)
    public BatchQueryVo<TableSemanticResponse> findAllTables(
            @Valid @CliOperationParam TableSemanticPageQuery query) {
        return BatchQueryConverter.toVo(
                tableSemanticService.getTablePage(query, users.checkAndGet()));
    }

    @CliOperation(
            name = "semantic.table.names",
            description = "列出数据源下当前用户可访问的语义表名。",
            readOnly = true)
    @GetMapping("/names")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_READ)
    public ListVo<String> listTableNames(@Valid @CliOperationParam DatasourceIdQuery query) {
        return new ListVo<>(
                tableSemanticService.listTableNames(query.datasourceId(), users.checkAndGet()));
    }

    @CliOperation(
            name = "semantic.table.domains",
            description = "列出数据源下语义表正在使用的领域名称。",
            readOnly = true)
    @GetMapping("/domains")
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_READ)
    public ListVo<String> listTableDomains(@Valid @CliOperationParam DatasourceIdQuery query) {
        return new ListVo<>(
                tableSemanticService.listAvailableDomains(
                        query.datasourceId(), users.checkAndGet()));
    }

    @CliOperation(
            name = "semantic.table.update",
            description = "更新表的领域、说明、数据粒度、业务唯一键和可见性；需要提交完整目标字段，写入前需用户确认。",
            constraints = {"数据粒度说明一行代表什么业务实体或事件", "业务唯一键由管理员声明，不创建数据库约束也不自动校验数据唯一性"},
            readOnly = false)
    @PutMapping
    @RequirePermission(PermissionEnum.SEMANTIC_TABLE_UPDATE)
    public ScalarVo<Boolean> updateTableSemantic(
            @Valid @CliOperationParam @RequestBody TableSemanticUpdateRequest request) {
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
