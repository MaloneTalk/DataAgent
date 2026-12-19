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
package io.github.malonetalk.service.metric.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.metric.MetricMatcher;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.converter.MetricPromptConverter;
import io.github.malonetalk.model.dto.MetricQueryDto;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Read-only metric lookup and paging; definition writes and their locks belong to MetricService. */
@Service
@RequiredArgsConstructor
public class MetricQueryServiceImpl implements MetricQueryService {
    private static final int CATALOG_SIZE = 20;
    private static final int CANDIDATE_BATCH = 64;
    private final DataPermissionService permissions;
    private final MetricInfoMapper metricInfoMapper;
    private final MetricConverter metricConverter;
    private final MetricPromptConverter metricPromptConverter;

    private final MetricDefinitionService definitions;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ToolResultBo catalog(Integer datasourceId, UserContextBo user, int page) {
        if (page < 1)
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("page 必须为正整数")
                    .toException();
        var scope = permissions.loadScope(user, datasourceId);
        var visible =
                readablePage(datasourceId, scope, (page - 1L) * CATALOG_SIZE, CATALOG_SIZE + 1);
        var summaries =
                visible.stream().limit(CATALOG_SIZE).map(metricConverter::toSummary).toList();
        return metricPromptConverter.catalog(summaries, page, visible.size() > CATALOG_SIZE);
    }

    /** 目录、推荐和模糊匹配共享来源约束；派生指标须在加载依赖后再确认来源。 */
    private LambdaQueryWrapper<MetricInfoPo> discoveryQuery(Integer datasourceId) {
        return Wrappers.<MetricInfoPo>lambdaQuery()
                .eq(MetricInfoPo::getDatasourceId, datasourceId)
                .and(
                        w ->
                                w.isNotNull(MetricInfoPo::getSourceTableId)
                                        .or()
                                        .eq(
                                                MetricInfoPo::getDefinitionType,
                                                MetricDefinitionType.FORMULA))
                .orderByAsc(MetricInfoPo::getName, MetricInfoPo::getId);
    }

    /** 页码按可读口径计数。数据库按稳定顺序分批取 key，跳过无权或失效的定义，只保留目标窗口。 */
    private List<MetricInfoBo> readablePage(
            Integer datasourceId, DataPermissionScopeBo scope, long skip, int limit) {
        if (!scope.unrestricted() && scope.tables().isEmpty()) return List.of();
        var query = discoveryQuery(datasourceId).select(MetricInfoPo::getMetricKey);
        var result = new ArrayList<MetricInfoBo>(limit);
        for (long page = 1; ; page++) {
            var batch =
                    metricInfoMapper.selectPage(new Page<>(page, CANDIDATE_BATCH, false), query);
            var keys = batch.getRecords().stream().map(MetricInfoPo::getMetricKey).toList();
            for (var definition : definitions.readableDefinitions(datasourceId, keys, scope)) {
                if (skip > 0) {
                    skip--;
                    continue;
                }
                result.add(definition.root());
                if (result.size() == limit) return result;
            }
            if (keys.size() < batch.getSize()) return result;
        }
    }

    /** An explicit key never falls back to fuzzy matching; duplicates remain a data conflict. */
    @Override
    public MetricLookupBo lookupCaliber(
            Integer datasourceId,
            Optional<String> metricKey,
            Optional<String> hint,
            UserContextBo user) {
        var scope = permissions.loadScope(user, datasourceId);
        var key = metricKey.map(String::strip).filter(value -> !value.isEmpty());
        if (key.isPresent()) {
            return definitions
                    .findAuthorized(datasourceId, key.get(), scope)
                    .map(metricPromptConverter::toResolvedLookup)
                    .orElseGet(() -> notFound(datasourceId, key.get(), scope));
        }
        String query =
                hint.map(String::strip)
                        .filter(value -> !value.isEmpty())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                                .message("metric_key 和 hint 至少填写一项")
                                                .toException());
        // 初筛仅读取名称与别名，命中后再批量加载依赖。不可见指标不能影响可见指标的匹配顺序。
        var names =
                metricInfoMapper.selectList(
                        discoveryQuery(datasourceId)
                                .select(
                                        MetricInfoPo::getMetricKey,
                                        MetricInfoPo::getName,
                                        MetricInfoPo::getAliases));
        var hits = MetricMatcher.hits(names.stream().map(metricConverter::toBo).toList(), query);
        var keys = hits.stream().map(h -> h.metric().getMetricKey()).distinct().toList();
        var byKey =
                definitions.readableDefinitions(datasourceId, keys, scope).stream()
                        .collect(
                                Collectors.toMap(
                                        r -> r.root().getMetricKey(), Function.identity()));
        if (byKey.isEmpty()) return notFound(datasourceId, query, scope);
        var matched =
                MetricMatcher.rank(
                        hits.stream()
                                .filter(hit -> byKey.containsKey(hit.metric().getMetricKey()))
                                .toList());
        var candidates =
                matched.candidates().stream().map(m -> byKey.get(m.getMetricKey())).toList();
        return candidates.size() == 1
                ? metricPromptConverter.toResolvedLookup(candidates.get(0))
                : metricPromptConverter.toCandidateLookup(candidates, matched.conflicting());
    }

    private MetricLookupBo notFound(
            Integer datasourceId, String query, DataPermissionScopeBo scope) {
        var suggestions = readablePage(datasourceId, scope, 0, 5);
        return new MetricLookupBo(
                MetricLookupBo.Status.NOT_FOUND,
                metricPromptConverter.formatNotFound(query, suggestions),
                List.of(),
                false);
    }

    @Override
    public MetricInfoBo getById(Integer id) {
        if (id == null) {
            throw new IllegalArgumentException("id 不能为空");
        }
        return metricConverter.toBo(requireById(id));
    }

    @Override
    public IPage<MetricInfoBo> page(MetricQueryDto dto) {
        long current = dto.getPage() == null ? 1L : dto.getPage();
        long size = dto.getPageSize() == null ? 20L : dto.getPageSize();
        Page<MetricInfoPo> page =
                metricInfoMapper.selectPage(
                        new Page<>(current, size),
                        Wrappers.<MetricInfoPo>lambdaQuery()
                                .eq(MetricInfoPo::getDatasourceId, dto.getDatasourceId())
                                .orderByAsc(MetricInfoPo::getName, MetricInfoPo::getId));
        return page.convert(metricConverter::toBo);
    }

    private MetricInfoPo requireById(Integer id) {
        MetricInfoPo po = metricInfoMapper.selectById(id);
        if (po == null) {
            throw new IllegalArgumentException("指标不存在: id=" + id);
        }
        return po;
    }
}
