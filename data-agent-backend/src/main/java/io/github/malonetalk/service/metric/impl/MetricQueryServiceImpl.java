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

import static io.github.malonetalk.common.SemanticConstants.METRIC_CANDIDATE_LIMIT;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.metric.MetricMatcher;
import io.github.malonetalk.helper.metric.MetricSuggestions;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricLookupBo.MatchField;
import io.github.malonetalk.model.bo.MetricLookupBo.TermKey;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSearchBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.converter.MetricPromptConverter;
import io.github.malonetalk.model.dto.MetricQueryDto;
import io.github.malonetalk.model.po.MetricInfoPo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.metric.MetricQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.MetricAliasUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Read-only metric lookup and paging; definition writes and their locks belong to MetricService. */
@Service
@RequiredArgsConstructor
public class MetricQueryServiceImpl implements MetricQueryService {
    private static final int CATALOG_SIZE = 20;
    private static final int SUGGESTION_LIMIT = 5;
    private static final int CANDIDATE_BATCH = 64;
    // 检索阶段仅取名称、别名与定位字段，较大批次减少往返。依赖解析仍按小批次限制展开规模。
    private static final int SEARCH_BATCH = 1024;
    private final DataPermissionService permissions;
    private final PermissionService users;
    private final SemanticMetadataQueryService metadata;
    private final MetricInfoMapper metricInfoMapper;
    private final MetricConverter metricConverter;
    private final MetricPromptConverter metricPromptConverter;
    private final MetricDefinitionService definitions;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ToolResultBo catalog(
            Integer datasourceId,
            ToolCallContext context,
            Optional<Integer> page,
            Optional<String> cursor) {
        if (page.orElse(1) < 1 || page.isPresent() && cursor.isPresent())
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("page 必须为正整数，不能与 cursor 同时使用")
                    .toException();
        var user = users.user(context.userId());
        permissions.requireActiveDatasource(user, datasourceId, context.datasourceIds());
        var scope = permissions.loadScope(user, datasourceId);
        // 游标仅定位，不授予访问权限。撤权、删除或失效时请从首页重新获取。
        var start = cursor.map(key -> position(datasourceId, scope, key));
        var visible =
                readablePage(
                        discovery(datasourceId, scope),
                        start,
                        (page.orElse(1) - 1L) * CATALOG_SIZE,
                        CATALOG_SIZE + 1);
        var summaries =
                visible.stream().limit(CATALOG_SIZE).map(metricConverter::toSummary).toList();
        return metricPromptConverter.catalog(
                summaries,
                cursor.isPresent() ? Optional.empty() : Optional.of(page.orElse(1)),
                visible.size() > CATALOG_SIZE);
    }

    private record Position(String name, int id) {}

    private Position position(Integer datasourceId, DataPermissionScopeBo scope, String key) {
        var anchor =
                definitions.readableDefinitions(datasourceId, List.of(key), scope, false).stream()
                        .findFirst()
                        .map(MetricResolutionBo::root)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                                .message("目录游标已失效，请从首页重新查询")
                                                .toException());
        return new Position(anchor.getName(), anchor.getId());
    }

    private record Discovery(
            Integer datasourceId, DataPermissionScopeBo scope, List<Integer> tableIds) {}

    /** 目录和按词检索共用授权范围，精确 key 无需扫描目录。 */
    private Discovery discovery(Integer datasourceId, DataPermissionScopeBo scope) {
        List<Integer> ids =
                scope.unrestricted()
                        ? List.of()
                        : metadata
                                .tables(datasourceId, List.copyOf(scope.tables().values()))
                                .stream()
                                .filter(SemanticAvailabilityHelper::hasPhysicalTable)
                                .map(TableInfo::getId)
                                .toList();
        return new Discovery(datasourceId, scope, ids);
    }

    /** 先下推基础指标表权限。派生指标没有来源 ID，仍须逐批检查依赖及隐藏列。 */
    private LambdaQueryWrapper<MetricInfoPo> discoveryQuery(Discovery source) {
        return Wrappers.<MetricInfoPo>lambdaQuery()
                .eq(MetricInfoPo::getDatasourceId, source.datasourceId())
                .and(
                        w -> {
                            w.eq(MetricInfoPo::getDefinitionType, MetricDefinitionType.FORMULA);
                            if (source.scope().unrestricted())
                                w.or().isNotNull(MetricInfoPo::getSourceTableId);
                            else if (!source.tableIds().isEmpty())
                                w.or().in(MetricInfoPo::getSourceTableId, source.tableIds());
                        })
                .orderByAsc(MetricInfoPo::getName, MetricInfoPo::getId);
    }

    /** 按可读口径计数。批次用名称和 ID 续查，不反复跳过之前批次的数据库记录。 */
    private List<MetricInfoBo> readablePage(
            Discovery source, Optional<Position> start, long skip, int limit) {
        if (!source.scope().unrestricted() && source.tableIds().isEmpty()) return List.of();
        var result = new ArrayList<MetricInfoBo>(limit);
        var cursor = start;
        while (true) {
            var rows = candidates(source, cursor, false);
            if (rows.isEmpty()) return result;
            var keys = rows.stream().map(MetricInfoPo::getMetricKey).toList();
            for (var definition :
                    definitions.readableDefinitions(
                            source.datasourceId(), keys, source.scope(), false)) {
                if (skip > 0) {
                    skip--;
                    continue;
                }
                result.add(definition.root());
                if (result.size() == limit) return result;
            }
            if (rows.size() < CANDIDATE_BATCH) return result;
            cursor = Optional.of(lastPosition(rows));
        }
    }

    private Position lastPosition(List<MetricInfoPo> rows) {
        var last = rows.get(rows.size() - 1);
        return new Position(last.getName(), last.getId());
    }

    /** 目录和提示检索均按名称及主键续查。用 ResultHandler 避免事务一级缓存保留每批别名。 */
    private List<MetricInfoPo> candidates(
            Discovery source, Optional<Position> cursor, boolean aliases) {
        var query = discoveryQuery(source);
        if (aliases)
            query.select(
                    MetricInfoPo::getId,
                    MetricInfoPo::getName,
                    MetricInfoPo::getMetricKey,
                    MetricInfoPo::getAliases);
        else query.select(MetricInfoPo::getId, MetricInfoPo::getName, MetricInfoPo::getMetricKey);
        cursor.ifPresent(
                last ->
                        query.and(
                                w ->
                                        w.gt(MetricInfoPo::getName, last.name())
                                                .or()
                                                .eq(MetricInfoPo::getName, last.name())
                                                .gt(MetricInfoPo::getId, last.id())));
        List<MetricInfoPo> rows = new ArrayList<>();
        metricInfoMapper.selectList(
                new Page<>(1, aliases ? SEARCH_BATCH : CANDIDATE_BATCH, false),
                query,
                ctx -> rows.add(ctx.getResultObject()));
        return rows;
    }

    /** 按页读取名称和别名，只保留与本次问题有关的检索词。 */
    private Map<String, Map<String, List<TermKey>>> findTerms(
            Discovery source, List<String> queries) {
        var terms = new LinkedHashMap<String, Map<String, List<TermKey>>>();
        queries.forEach(query -> terms.put(query, new LinkedHashMap<>()));
        if (!source.scope().unrestricted() && source.tableIds().isEmpty()) return terms;
        Optional<Position> cursor = Optional.empty();
        while (true) {
            var rows = candidates(source, cursor, true);
            MetricMatcher.collectTerms(terms, rows);
            if (rows.size() < SEARCH_BATCH) return terms;
            cursor = Optional.of(lastPosition(rows));
        }
    }

    /** 在同一事务快照中完成匹配和授权，允许外层澄清事务捕获超限错误并保存取消请求。 */
    @Override
    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ,
            noRollbackFor = BusinessException.class)
    public MetricLookupBo lookupCaliber(
            Integer datasourceId,
            Optional<String> metricKey,
            MetricSearchBo search,
            UserContextBo user,
            boolean includeDimensions) {
        var scope = permissions.loadScope(user, datasourceId);
        if (metricKey.isPresent()) {
            var resolved =
                    definitions.findAuthorized(
                            datasourceId, metricKey.get(), scope, includeDimensions);
            if (resolved.isEmpty()) return MetricLookupBo.notFound();
            // 只有通过定义授权的用户才能区分未绑定来源与不存在。
            if (resolved.get().tableName().isEmpty())
                throw BusinessErrorBuilder.forType(ErrorType.METRIC_SOURCE_MISSING).toException();
            return metricConverter.toKeyLookup(resolved.get(), metricKey.get());
        }
        var source = discovery(datasourceId, scope);
        var queries = search.queries().stream().map(MetricAliasUtils::normalize).toList();
        var indexes = findTerms(source, queries);
        // 大模型负责提取完整目标。后端不删除时间或业务限定，自动生成的括注简称也只作建议。
        var exact = new LinkedHashMap<String, List<TermKey>>();
        indexes.forEach(
                (query, terms) ->
                        exact.put(
                                query,
                                terms.getOrDefault(query, List.of()).stream()
                                        .filter(k -> k.field() != MatchField.SHORT_NAME)
                                        .toList()));
        // 各目标共同授权一次，每个 key 至多解析一次，复用本批口径的依赖和表列快照。
        var keys =
                exact.values().stream().flatMap(List::stream).map(TermKey::key).distinct().toList();
        var byKey = new HashMap<String, MetricResolutionBo>();
        readable(source, keys, includeDimensions)
                .limit(METRIC_CANDIDATE_LIMIT + 1L)
                .forEach(r -> byKey.put(r.root().getMetricKey(), r));
        if (byKey.size() > METRIC_CANDIDATE_LIMIT)
            throw BusinessErrorBuilder.forType(ErrorType.METRIC_CANDIDATE_LIMIT_EXCEEDED)
                    .toException();
        exact.replaceAll((term, matches) -> MetricMatcher.rankedKeys(matches, byKey.keySet()));
        var matches = MetricMatcher.groupExact(exact);
        var missing = new LinkedHashMap<String, List<String>>();
        exact.forEach(
                (term, available) -> {
                    if (available.isEmpty())
                        missing.put(term, MetricSuggestions.suggest(indexes.get(term), term));
                });
        if (missing.isEmpty()) return metricConverter.toLookup(matches, byKey, exact);
        return metricConverter.incomplete(exact, suggestions(source, missing, keys, byKey));
    }

    /** 按各目标的相关性顺序分批授权建议。共用命中与拒绝记录，不重复查询，也不让不可读项占满名额。 */
    private Map<String, List<MetricInfoBo>> suggestions(
            Discovery source,
            Map<String, List<String>> missing,
            List<String> exactKeys,
            Map<String, MetricResolutionBo> readableExact) {
        var checked = new HashSet<>(exactKeys);
        var available = new HashMap<String, MetricInfoBo>();
        readableExact.forEach((key, r) -> available.put(key, r.root()));
        var results = new LinkedHashMap<String, List<MetricInfoBo>>();
        missing.keySet().forEach(term -> results.put(term, new ArrayList<>()));
        for (int offset = 0; ; offset += CANDIDATE_BATCH) {
            var batch = new LinkedHashMap<String, List<String>>();
            for (var entry : missing.entrySet()) {
                var keys = entry.getValue();
                if (offset >= keys.size() || results.get(entry.getKey()).size() >= SUGGESTION_LIMIT)
                    continue;
                batch.put(
                        entry.getKey(),
                        keys.subList(offset, Math.min(offset + CANDIDATE_BATCH, keys.size())));
            }
            if (batch.isEmpty()) return results;
            var keys = batch.values().stream().flatMap(List::stream).filter(checked::add).toList();
            readable(source, keys, false)
                    .forEach(r -> available.put(r.root().getMetricKey(), r.root()));
            batch.forEach(
                    (term, candidates) -> {
                        var selected = results.get(term);
                        candidates.stream()
                                .filter(available::containsKey)
                                .map(available::get)
                                .limit(SUGGESTION_LIMIT - selected.size())
                                .forEach(selected::add);
                    });
        }
    }

    private Stream<MetricResolutionBo> readable(
            Discovery source, List<String> keys, boolean includeDimensions) {
        return IntStream.iterate(0, start -> start < keys.size(), start -> start + CANDIDATE_BATCH)
                .mapToObj(
                        start ->
                                keys.subList(start, Math.min(start + CANDIDATE_BATCH, keys.size())))
                .flatMap(
                        batch ->
                                definitions
                                        .readableDefinitions(
                                                source.datasourceId(),
                                                batch,
                                                source.scope(),
                                                includeDimensions)
                                        .stream());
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
