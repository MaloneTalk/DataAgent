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
package io.github.malonetalk.service.tool.impl;

import static io.github.malonetalk.common.SemanticConstants.DEFAULT_DOMAIN;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.malonetalk.helper.semantic.SemanticAvailabilityHelper;
import io.github.malonetalk.helper.semantic.SemanticMatcher;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.bo.SemanticSearchBo;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.PromptConverter;
import io.github.malonetalk.model.converter.SemanticSearchConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.semantic.DomainService;
import io.github.malonetalk.service.semantic.JoinPathService;
import io.github.malonetalk.service.semantic.SemanticMergeService;
import io.github.malonetalk.service.tool.SemanticSearchService;
import io.github.malonetalk.spi.ExecutionHandle;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class SemanticSearchServiceImpl implements SemanticSearchService {
    private static final int BATCH_SIZE = 128;

    private record Ranked(int score, TablePromptResponse hit) {}

    private static final Comparator<Ranked> ORDER =
            Comparator.comparingInt(Ranked::score).reversed().thenComparing(r -> r.hit().name());

    private final PermissionService users;
    private final DataPermissionService permissions;
    private final SemanticMergeService merge;
    private final ColumnSemanticInfoMapper columns;
    private final JoinPathService paths;
    private final DomainService domainService;
    private final TableInfoMapper tables;
    private final SemanticSearchConverter converter;

    @Override
    public ToolResultBo tables(
            Integer datasourceId,
            List<String> domains,
            Optional<String> hint,
            Optional<Integer> topK,
            ToolCallContext context) {
        var user = users.user(context.userId());
        var datasource =
                permissions.requireActiveDatasource(user, datasourceId, context.datasourceIds());
        var scope = permissions.loadScope(user, datasourceId);
        var search = converter.query(hint, topK, false);
        if (search.isEmpty()) {
            return converter.catalog(
                    datasource, merge.listVisibleTablesByDomains(datasource, domains, scope));
        }
        var query = search.get();
        if (!scope.unrestricted() && scope.tables().isEmpty())
            return converter.ranked(datasource, List.of(), 0);
        var labels = new HashMap<String, String>();
        domainService
                .listDomainPrompts()
                .forEach(d -> labels.put(SemanticUtils.normalizeDomain(d.name()), d.description()));
        var selected =
                domains.stream()
                        .filter(d -> d != null && !d.isBlank())
                        .map(SemanticUtils::normalizeDomain)
                        .collect(Collectors.toSet());
        // 按主键续读元数据，先裁剪授权和领域再批取列。全程仅保留最相关的 K 个表摘要。
        var best = new PriorityQueue<>(ORDER.reversed());
        int count = 0;
        int lastId = 0;
        while (true) {
            context.execution().ifPresent(ExecutionHandle::checkCancelled);
            var rows = tableBatch(datasourceId, lastId, scope, selected);
            var visible =
                    rows.stream()
                            .filter(SemanticAvailabilityHelper::isTableAvailable)
                            .filter(t -> scope.canTable(t.getTableName()))
                            .filter(
                                    t ->
                                            selected.isEmpty()
                                                    || selected.contains(
                                                            SemanticUtils.normalizeDomain(
                                                                    t.getDomain())))
                            .toList();
            var columns = visibleColumns(datasourceId, visible, scope);
            for (var table : visible) {
                var fields = columns.getOrDefault(table.getId(), List.of());
                var match =
                        SemanticMatcher.table(
                                query,
                                table,
                                fields,
                                labels.getOrDefault(
                                        SemanticUtils.normalizeDomain(table.getDomain()), ""));
                if (match.score() == 0) continue;
                count++;
                best.add(
                        new Ranked(
                                match.score(),
                                PromptConverter.mapTablePrompt(table, match.columns())));
                if (best.size() > query.topK()) best.remove();
            }
            if (rows.size() < BATCH_SIZE) break;
            lastId = rows.get(rows.size() - 1).getId();
        }
        return converter.ranked(
                datasource, best.stream().sorted(ORDER).map(Ranked::hit).toList(), count);
    }

    /** 先在库内缩小可见表范围。角色范围过大时避免构造巨型 IN，调用处始终重新校验授权。 */
    private List<TableInfo> tableBatch(
            Integer datasourceId, int lastId, DataPermissionScopeBo scope, Set<String> domains) {
        var query =
                Wrappers.<TableInfo>lambdaQuery()
                        .select(
                                TableInfo::getId,
                                TableInfo::getTableName,
                                TableInfo::getDomain,
                                TableInfo::getTableDescription,
                                TableInfo::getDataGranularity,
                                TableInfo::getIsVisible,
                                TableInfo::getPhysicalStatus)
                        .eq(TableInfo::getDatasourceId, datasourceId)
                        .eq(TableInfo::getIsVisible, true)
                        .and(
                                q ->
                                        q.eq(TableInfo::getPhysicalStatus, true)
                                                .or()
                                                .isNull(TableInfo::getPhysicalStatus))
                        .gt(TableInfo::getId, lastId)
                        .orderByAsc(TableInfo::getId);
        if (!scope.unrestricted() && scope.tables().size() <= 1024)
            query.in(TableInfo::getTableName, scope.tables().values());
        if (!domains.isEmpty()) {
            query.and(
                    q -> {
                        q.in(TableInfo::getDomain, domains);
                        if (domains.contains(DEFAULT_DOMAIN))
                            q.or().isNull(TableInfo::getDomain).or().eq(TableInfo::getDomain, "");
                    });
        }
        var rows = new ArrayList<TableInfo>(BATCH_SIZE);
        tables.selectList(
                new Page<>(1, BATCH_SIZE, false), query, ctx -> rows.add(ctx.getResultObject()));
        return rows;
    }

    /** 表名来自同一批已授权的表，检索列只读排序所需的三个字段，避免重复关联表和缓存整批列详情。 */
    private Map<Integer, List<ColumnPromptResponse>> visibleColumns(
            Integer datasourceId, List<TableInfo> visible, DataPermissionScopeBo scope) {
        if (visible.isEmpty()) return Map.of();
        var names =
                visible.stream()
                        .collect(Collectors.toMap(TableInfo::getId, TableInfo::getTableName));
        var query =
                Wrappers.<ColumnInfo>lambdaQuery()
                        .select(
                                ColumnInfo::getTableId,
                                ColumnInfo::getColumnName,
                                ColumnInfo::getColumnDescription)
                        .eq(ColumnInfo::getDatasourceId, datasourceId)
                        .in(ColumnInfo::getTableId, names.keySet())
                        .eq(ColumnInfo::getIsVisible, true)
                        .and(
                                q ->
                                        q.eq(ColumnInfo::getPhysicalStatus, true)
                                                .or()
                                                .isNull(ColumnInfo::getPhysicalStatus));
        var result = new HashMap<Integer, List<ColumnPromptResponse>>();
        columns.selectList(
                query,
                ctx -> {
                    var column = ctx.getResultObject();
                    if (scope.canColumn(names.get(column.getTableId()), column.getColumnName())) {
                        result.computeIfAbsent(column.getTableId(), id -> new ArrayList<>())
                                .add(PromptConverter.mapColumnPrompt(column));
                    }
                });
        return result;
    }

    @Override
    public ToolResultBo schema(
            Integer datasourceId,
            String tableName,
            List<String> targetTables,
            Optional<String> hint,
            Optional<Integer> topK,
            ToolCallContext context) {
        var query = converter.query(hint, topK, true);
        var user = users.user(context.userId());
        var datasource =
                permissions.requireActiveDatasource(user, datasourceId, context.datasourceIds());
        var scope = permissions.loadScope(user, datasourceId);
        String table = scope.requireTable(tableName);
        var schema =
                merge.getTableSchema(
                        datasource, table, scope, query.isEmpty() && targetTables.isEmpty());
        var plans =
                targetTables.isEmpty()
                        ? Optional.<JoinPathResultBo>empty()
                        : Optional.of(paths.findPaths(datasource, table, targetTables, scope));
        return converter.schema(
                datasource,
                table,
                schema,
                plans,
                query.map(q -> SemanticMatcher.columns(q, schema.columns())),
                query.map(SemanticSearchBo::topK).orElse(0));
    }
}
