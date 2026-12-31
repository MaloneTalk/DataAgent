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
package io.github.malonetalk.service.semantic.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.common.SemanticConstants;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.DomainInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DomainPromptResponse;
import io.github.malonetalk.model.dto.DomainCreateRequest;
import io.github.malonetalk.model.dto.DomainPageQuery;
import io.github.malonetalk.model.dto.DomainUpdateRequest;
import io.github.malonetalk.model.po.DomainInfo;
import io.github.malonetalk.service.semantic.DomainService;
import io.github.malonetalk.utils.PageQueryUtils;
import io.github.malonetalk.utils.RequestAssertUtils;
import io.github.malonetalk.utils.SemanticUtils;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DomainServiceImpl implements DomainService {

    private final DomainInfoMapper domainInfoMapper;
    private final TableInfoMapper tableInfoMapper;

    @Override
    public IPage<DomainInfo> getDomainPage(DomainPageQuery query) {
        int pageNumber = PageQueryUtils.resolvePage(query.page());
        int pageSize = PageQueryUtils.resolvePageSize(query.pageSize());
        boolean sortDescending = SemanticUtils.isDescendingSort(query.sortOrder());
        IPage<DomainInfo> page =
                domainInfoMapper.selectPage(
                        new Page<>(pageNumber, pageSize),
                        new DomainPageQuery(
                                pageNumber,
                                pageSize,
                                SemanticUtils.trimToNull(query.keyword()),
                                query.sortOrder()),
                        sortDescending);
        return page;
    }

    @Override
    public DomainInfo requireById(Integer id) {
        RequestAssertUtils.requireNonNull(id, "id must not be null.");
        return Optional.ofNullable(domainInfoMapper.selectById(id))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("Domain does not exist: id=" + id)
                                        .toException());
    }

    @Override
    public DomainInfo create(DomainCreateRequest request) {
        String normalizedName =
                SemanticUtils.normalizeObjectName(
                        request.name(), "Missing domain name for domain creation.");
        DomainInfo existing = domainInfoMapper.selectByName(normalizedName);
        if (existing != null) {
            throw BusinessErrorBuilder.forType(ErrorType.DOMAIN_NAME_ALREADY_EXISTS)
                    .message("Domain name already exists: " + normalizedName)
                    .toException();
        }
        DomainInfo domainInfo = new DomainInfo();
        domainInfo.setName(normalizedName);
        domainInfo.setDescription(SemanticUtils.trimToNull(request.description()));
        domainInfo.setCreateTime(LocalDateTime.now());
        domainInfo.setUpdateTime(LocalDateTime.now());
        domainInfoMapper.insert(domainInfo);
        return domainInfo;
    }

    @Transactional
    @Override
    public DomainInfo update(Integer id, DomainUpdateRequest request) {
        RequestAssertUtils.requireNonNull(id, "id must not be null.");
        DomainInfo existing =
                Optional.ofNullable(domainInfoMapper.selectByIdForUpdate(id))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                                .message("Domain does not exist: id=" + id)
                                                .toException());
        String previousName = existing.getName();
        String normalizedName =
                SemanticUtils.normalizeObjectName(
                        request.name(), "Missing domain name for domain update.");
        if (!normalizedName.equalsIgnoreCase(previousName)
                && (SemanticConstants.DEFAULT_DOMAIN.equalsIgnoreCase(previousName)
                        || SemanticConstants.DEFAULT_DOMAIN.equals(normalizedName))) {
            throw BusinessErrorBuilder.forType(ErrorType.DOMAIN_DEFAULT_PROTECTED)
                    .message("The default domain name is reserved and cannot be renamed.")
                    .toException();
        }
        DomainInfo nameConflict = domainInfoMapper.selectByName(normalizedName);
        if (nameConflict != null && !nameConflict.getId().equals(id)) {
            throw BusinessErrorBuilder.forType(ErrorType.DOMAIN_NAME_ALREADY_EXISTS)
                    .message("Domain name already exists: " + normalizedName)
                    .toException();
        }
        existing.setName(normalizedName);
        existing.setDescription(SemanticUtils.trimToNull(request.description()));
        existing.setUpdateTime(LocalDateTime.now());
        domainInfoMapper.updateById(existing);
        if (!normalizedName.equals(previousName)) {
            tableInfoMapper.updateDomain(previousName, normalizedName, existing.getUpdateTime());
        }
        return existing;
    }

    @Override
    public void delete(Integer id) {
        RequestAssertUtils.requireNonNull(id, "id must not be null.");
        DomainInfo existing = requireById(id);
        if (SemanticConstants.DEFAULT_DOMAIN.equalsIgnoreCase(existing.getName())) {
            throw BusinessErrorBuilder.forType(ErrorType.DOMAIN_DEFAULT_PROTECTED)
                    .message("The default domain cannot be deleted: " + existing.getName())
                    .toException();
        }
        int referenceCount = tableInfoMapper.countByDomain(existing.getName());
        if (referenceCount > 0) {
            throw BusinessErrorBuilder.forType(ErrorType.DOMAIN_IN_USE)
                    .message("Domain is currently in use: " + existing.getName())
                    .toException();
        }
        domainInfoMapper.deleteByIds(List.of(id));
    }

    @Override
    public List<String> listDomainNames() {
        return domainInfoMapper.selectAll().stream()
                .map(DomainInfo::getName)
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .toList();
    }

    @Override
    public List<DomainPromptResponse> listDomainPrompts() {
        return domainInfoMapper.selectAll().stream()
                .map(
                        domain ->
                                new DomainPromptResponse(
                                        domain.getName(),
                                        SemanticUtils.trimToNull(domain.getDescription())))
                .toList();
    }
}
