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
import io.github.malonetalk.model.converter.DomainConverter;
import io.github.malonetalk.model.dto.DomainCreateRequest;
import io.github.malonetalk.model.dto.DomainPageQuery;
import io.github.malonetalk.model.dto.DomainUpdateRequest;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.DomainVo;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.semantic.DomainService;
import io.github.malonetalk.utils.RequestAssertUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/domains")
@RequiredArgsConstructor
public class DomainController {

    private final DomainService domainService;
    private final DomainConverter converter;

    @CliOperation(name = "semantic.domain.list", description = "分页读取数据领域定义。", readOnly = true)
    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_READ)
    public BatchQueryVo<DomainVo> findDomains(@Valid @CliOperationParam DomainPageQuery query) {
        return BatchQueryConverter.toVo(domainService.getDomainPage(query), converter::toVo);
    }

    @CliOperation(name = "semantic.domain.names", description = "列出全部数据领域名称。", readOnly = true)
    @GetMapping("/names")
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_READ)
    public ListVo<String> listDomainNames() {
        return new ListVo<>(domainService.listDomainNames());
    }

    @CliOperation(
            name = "semantic.domain.get",
            description = "按领域 ID 读取数据领域名称和说明。",
            readOnly = true)
    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_READ)
    public DomainVo findById(@PathVariable Integer id) {
        requireNonNegativeId(id);
        return converter.toVo(domainService.requireById(id));
    }

    @CliOperation(
            name = "semantic.domain.create",
            description = "创建数据领域；写入前需用户确认。",
            constraints = {"领域用于按业务主题分类表，帮助 Agent 判断应查询哪些表"},
            readOnly = false)
    @PostMapping
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_CREATE)
    public DomainVo create(@Valid @CliOperationParam @RequestBody DomainCreateRequest request) {
        return converter.toVo(domainService.create(request));
    }

    @CliOperation(
            name = "semantic.domain.update",
            description = "修改数据领域名称和说明；写入前需用户确认。",
            constraints = {"领域用于按业务主题分类表，帮助 Agent 判断应查询哪些表"},
            readOnly = false)
    @PutMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_UPDATE)
    public DomainVo update(
            @PathVariable Integer id,
            @Valid @CliOperationParam @RequestBody DomainUpdateRequest request) {
        requireNonNegativeId(id);
        return converter.toVo(domainService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_DELETE)
    public ScalarVo<Boolean> delete(@PathVariable Integer id) {
        requireNonNegativeId(id);
        domainService.delete(id);
        return new ScalarVo<>(true);
    }

    private void requireNonNegativeId(Integer id) {
        RequestAssertUtils.requireNonNegative(id, "id must be non-negative.");
    }
}
