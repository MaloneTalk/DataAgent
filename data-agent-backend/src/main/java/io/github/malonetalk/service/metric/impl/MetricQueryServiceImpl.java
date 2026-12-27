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
import static io.github.malonetalk.common.SemanticConstants.METRIC_GROUP_LIMIT;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.malonetalk.enums.MetricDefinitionType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.metric.MetricMatcher;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.mapper.DatasourceMapper;
import io.github.malonetalk.mapper.MetricInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.MetricInfoBo;
import io.github.malonetalk.model.bo.MetricLookupBo;
import io.github.malonetalk.model.bo.MetricLookupBo.Hit;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.MetricSearchIndexBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.converter.MetricPromptConverter;
import io.github.malonetalk.model.dto.MetricQueryDto;
import io.github.malonetalk.model.po.DatasourcePo;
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
    private static final int SEARCH_BATCH = 512;
    private final DataPermissionService permissions;
    private final PermissionService users;
    private final SemanticMetadataQueryService metadata;
    private final DatasourceMapper datasources;

    private final Cache<Integer, MetricSearchIndexBo> indexes =
            Caffeine.newBuilder().maximumSize(16).build();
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

    /** 仅目录浏览需要预加载授权表清单。 */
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
    private LambdaQueryWrapper<MetricInfoPo> discoveryQuery(
            Integer datasourceId, Optional<List<Integer>> tableIds) {
        return Wrappers.<MetricInfoPo>lambdaQuery()
                .eq(MetricInfoPo::getDatasourceId, datasourceId)
                .and(
                        w -> {
                            w.eq(MetricInfoPo::getDefinitionType, MetricDefinitionType.FORMULA);
                            if (tableIds.isEmpty())
                                w.or().isNotNull(MetricInfoPo::getSourceTableId);
                            else if (!tableIds.get().isEmpty())
                                w.or().in(MetricInfoPo::getSourceTableId, tableIds.get());
                        })
                .orderByAsc(MetricInfoPo::getName, MetricInfoPo::getId);
    }

    /** 按可读口径计数。批次用名称和 ID 续查，不反复跳过之前批次的数据库记录。 */
    private List<MetricInfoBo> readablePage(
            Discovery source, Optional<Position> start, long skip, int limit) {
        if (!source.scope().unrestricted() && source.tableIds().isEmpty()) return List.of();
        var result = new ArrayList<MetricInfoBo>(limit);
        var cursor = start;
        Optional<List<Integer>> tables =
                source.scope().unrestricted() ? Optional.empty() : Optional.of(source.tableIds());
        while (true) {
            var rows = candidates(discoveryQuery(source.datasourceId(), tables), cursor, false);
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
            LambdaQueryWrapper<MetricInfoPo> query, Optional<Position> cursor, boolean aliases) {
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

    @Override
    public Optional<Long> searchVersion(Integer datasourceId) {
        return Optional.ofNullable(
                        datasources.selectOne(
                                Wrappers.<DatasourcePo>lambdaQuery()
                                        .select(DatasourcePo::getMetricSearchVersion)
                                        .eq(DatasourcePo::getId, datasourceId)))
                .map(DatasourcePo::getMetricSearchVersion);
    }

    private MetricSearchIndexBo indexFor(Integer datasourceId, long version) {
        var current = indexes.getIfPresent(datasourceId);
        if (current != null && current.version() == version) return current;
        // 按数据源原子重建。迟到的旧事务只使用自己的快照，不能覆盖已缓存的新版本。
        var index =
                indexes.asMap()
                        .compute(
                                datasourceId,
                                (id, cached) ->
                                        cached != null && cached.version() >= version
                                                ? cached
                                                : buildIndex(id, version));
        return index.version() == version ? index : buildIndex(datasourceId, version);
    }

    private MetricSearchIndexBo buildIndex(Integer datasourceId, long version) {
        var terms = new MetricConverter.SearchTerms();
        Optional<Position> cursor = Optional.empty();
        while (true) {
            var rows = candidates(discoveryQuery(datasourceId, Optional.empty()), cursor, true);
            terms.add(rows);
            if (rows.size() < SEARCH_BATCH) break;
            cursor = Optional.of(lastPosition(rows));
        }
        return terms.build(version);
    }

    /**
     * 版本和索引内容须在同一快照内读取。只读检索允许外层澄清事务捕获超限错误并保存取消请求。
     */
    @Override
    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ,
            noRollbackFor = BusinessException.class)
    public MetricLookupBo lookupCaliber(
            Integer datasourceId,
            Optional<String> metricKey,
            Optional<String> hint,
            UserContextBo user,
            boolean includeDimensions) {
        var scope = permissions.loadScope(user, datasourceId);
        var key = metricKey.map(String::strip).filter(value -> !value.isEmpty());
        if (key.isPresent()) {
            var resolved =
                    definitions.findAuthorized(datasourceId, key.get(), scope, includeDimensions);
            if (resolved.isEmpty()) return MetricLookupBo.notFound(List.of());
            // 只有通过定义授权的用户才能区分未绑定来源与不存在。
            if (resolved.get().tableName().isEmpty())
                throw BusinessErrorBuilder.forType(ErrorType.METRIC_SOURCE_MISSING).toException();
            return MetricLookupBo.resolved(List.of(resolved.get()));
        }
        String query =
                hint.map(String::strip)
                        .filter(value -> !value.isEmpty())
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                                                .message("metric_key 和 hint 至少填写一项")
                                                .toException());
        if (!scope.unrestricted() && scope.tables().isEmpty())
            return MetricLookupBo.notFound(List.of());
        var version = searchVersion(datasourceId);
        if (version.isEmpty()) return MetricLookupBo.notFound(List.of());
        var index = indexFor(datasourceId, version.get());
        String normalized = MetricAliasUtils.normalize(query);
        // 只有可读的完整匹配才有优先权，避免未授权指标遮挡短语。
        var exact =
                matchReadable(
                        datasourceId,
                        scope,
                        index.version(),
                        includeDimensions,
                        MetricMatcher.exact(index, normalized));
        if (exact.isPresent()) return exact.get();
        var phrases =
                matchReadable(
                        datasourceId,
                        scope,
                        index.version(),
                        includeDimensions,
                        MetricMatcher.phrases(index, normalized));
        if (phrases.isPresent()) return phrases.get();
        var related = MetricMatcher.suggestions(index, normalized);
        var suggestions =
                readable(datasourceId, scope, related, false)
                        .limit(SUGGESTION_LIMIT)
                        .map(MetricResolutionBo::root)
                        .toList();
        return MetricLookupBo.notFound(suggestions);
    }

    private Stream<MetricResolutionBo> readable(
            Integer datasourceId,
            DataPermissionScopeBo scope,
            List<String> keys,
            boolean includeDimensions) {
        return IntStream.iterate(0, start -> start < keys.size(), start -> start + CANDIDATE_BATCH)
                .mapToObj(
                        start ->
                                keys.subList(start, Math.min(start + CANDIDATE_BATCH, keys.size())))
                .flatMap(
                        batch ->
                                definitions
                                        .readableDefinitions(
                                                datasourceId, batch, scope, includeDimensions)
                                        .stream());
    }

    /** 每轮只授权未被更长命中包含的词。长词无可读定义时，下一轮再检查其覆盖的短词。 */
    private Optional<MetricLookupBo> matchReadable(
            Integer datasourceId,
            DataPermissionScopeBo scope,
            long version,
            boolean includeDimensions,
            List<Hit> hits) {
        var checked = new HashSet<String>();
        var byKey = new HashMap<String, MetricResolutionBo>();
        while (!hits.isEmpty()) {
            var outer = MetricMatcher.outermost(hits);
            var terms = new LinkedHashMap<String, List<String>>();
            for (var hit : outer) terms.putIfAbsent(hit.term(), hit.keys());
            var keys = terms.values().stream().flatMap(List::stream).filter(checked::add).toList();

            // 这些词一旦可读就不会再被短词覆盖。只多读一个可读结果即可判定超限。
            // 回退后命中词可能变少，已有可读结果仍按整轮预算计算，单组限制在分组时校验。
            int limit =
                    byKey.isEmpty() && terms.size() == 1
                            ? METRIC_GROUP_LIMIT
                            : METRIC_CANDIDATE_LIMIT;
            readable(datasourceId, scope, keys, includeDimensions)
                    .limit(limit + 1L - byKey.size())
                    .forEach(r -> byKey.put(r.root().getMetricKey(), r));
            if (byKey.size() > limit)
                throw BusinessErrorBuilder.forType(ErrorType.METRIC_CANDIDATE_LIMIT_EXCEEDED)
                        .toException();
            terms.replaceAll((term, values) -> values.stream().filter(byKey::containsKey).toList());
            var hidden = new HashSet<String>();
            for (var entry : terms.entrySet()) {
                if (entry.getValue().isEmpty()) hidden.add(entry.getKey());
            }
            if (hidden.isEmpty()) {
                var visible =
                        outer.stream()
                                .map(h -> new Hit(h.start(), h.term(), terms.get(h.term())))
                                .toList();
                return Optional.of(
                        metricConverter.toLookup(
                                MetricMatcher.groupOutermost(visible), byKey, version));
            }
            hits = hits.stream().filter(h -> !hidden.contains(h.term())).toList();
        }
        return Optional.empty();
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
