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
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.converter.DomainConverter;
import io.github.malonetalk.model.dto.DomainCreateRequest;
import io.github.malonetalk.model.dto.DomainPageQuery;
import io.github.malonetalk.model.dto.DomainUpdateRequest;
import io.github.malonetalk.model.po.DomainInfo;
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

    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_READ)
    public PageResponse<DomainVo> findDomains(@Valid DomainPageQuery query) {
        var page = domainService.getDomainPage(query);
        return PageResponse.of(
                page.items().stream().map(converter::toVo).toList(),
                page.total(),
                page.page(),
                page.pageSize());
    }

    @GetMapping("/names")
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_READ)
    public ListVo<String> listDomainNames() {
        return new ListVo<>(domainService.listDomainNames());
    }

    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_READ)
    public DomainVo findById(@PathVariable Integer id) {
        requireNonNegativeId(id);
        DomainInfo domain = domainService.findById(id);
        if (domain == null) {
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                    .message("Domain not found.")
                    .toException();
        }
        return converter.toVo(domain);
    }

    @PostMapping
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_CREATE)
    public DomainVo create(@Valid @RequestBody DomainCreateRequest request) {
        return converter.toVo(domainService.create(request));
    }

    @PutMapping("/{id}")
    @RequirePermission(PermissionEnum.SEMANTIC_DOMAIN_UPDATE)
    public DomainVo update(
            @PathVariable Integer id, @Valid @RequestBody DomainUpdateRequest request) {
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
