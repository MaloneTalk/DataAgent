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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.MetricInfoMapper;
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
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Read-only metric lookup and paging; definition writes and their locks belong to MetricService. */
@Service
@RequiredArgsConstructor
public class MetricQueryServiceImpl implements MetricQueryService {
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
        var candidates = new Page<MetricInfoPo>(page, 20);
        var summaries =
                readablePage(datasourceId, candidates, user).stream()
                        .map(metricConverter::toSummary)
                        .toList();
        return metricPromptConverter.catalog(summaries, page, candidates.hasNext());
    }

    /** 目录和未命中推荐仅取候选 key，返回前按当前权限检查来源和依赖。 */
    private List<MetricInfoBo> readablePage(
            Integer datasourceId, Page<MetricInfoPo> page, UserContextBo user) {
        metricInfoMapper.selectPage(
                page,
                Wrappers.<MetricInfoPo>lambdaQuery()
                        .select(MetricInfoPo::getMetricKey)
                        .eq(MetricInfoPo::getDatasourceId, datasourceId)
                        .and(
                                w ->
                                        w.isNotNull(MetricInfoPo::getSourceTableId)
                                                .or()
                                                .eq(
                                                        MetricInfoPo::getDefinitionType,
                                                        MetricDefinitionType.FORMULA))
                        .orderByAsc(MetricInfoPo::getName, MetricInfoPo::getId));
        var keys = page.getRecords().stream().map(MetricInfoPo::getMetricKey).toList();
        return definitions.readableMetrics(datasourceId, keys, user);
    }

    /** An explicit key never falls back to fuzzy matching; duplicates remain a data conflict. */
    @Override
    public MetricLookupBo lookupCaliber(
            Integer datasourceId,
            Optional<String> metricKey,
            Optional<String> hint,
            UserContextBo user) {
        var key = metricKey.map(String::strip).filter(value -> !value.isEmpty());
        if (key.isPresent()) {
            List<MetricInfoBo> exact =
                    toBoList(metricInfoMapper.selectAllByKey(datasourceId, key.get()));
            if (exact.size() > 1) {
                throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                        .message("同一数据源存在重复的有效指标 key: " + key.get())
                        .toException();
            }
            return exact.isEmpty()
                    ? notFound(datasourceId, key.get(), user)
                    : metricPromptConverter.toResolvedLookup(exact.get(0));
        }
        String query =
                hint.map(String::strip)
                        .filter(value -> !value.isEmpty())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                                .message("metric_key 和 hint 至少填写一项")
                                                .toException());
        var matched =
                MetricMatcher.match(
                        toBoList(metricInfoMapper.selectByDatasource(datasourceId)), query);
        if (matched.candidates().isEmpty()) return notFound(datasourceId, query, user);
        if (matched.candidates().size() == 1)
            return metricPromptConverter.toResolvedLookup(matched.candidates().get(0));
        // 冲突候选由澄清服务统一校验权限并记录版本，独立候选直接展示前须先过滤。
        if (matched.conflicting())
            return metricPromptConverter.toCandidateLookup(matched.candidates(), true);
        var keys = matched.candidates().stream().map(MetricInfoBo::getMetricKey).toList();
        var visible = definitions.readableMetrics(datasourceId, keys, user);
        return visible.isEmpty()
                ? notFound(query, List.of())
                : metricPromptConverter.toCandidateLookup(visible, false);
    }

    private MetricLookupBo notFound(Integer datasourceId, String query, UserContextBo user) {
        return notFound(query, readablePage(datasourceId, new Page<>(1, 5, false), user));
    }

    private MetricLookupBo notFound(String query, List<MetricInfoBo> suggestions) {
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

    private List<MetricInfoBo> toBoList(List<MetricInfoPo> pos) {
        return pos.stream().map(metricConverter::toBo).toList();
    }
}
