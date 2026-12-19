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
package io.github.malonetalk.service.asset.impl;

import static io.github.malonetalk.utils.RequestAssertUtils.requireNonNull;
import static io.github.malonetalk.utils.RequestAssertUtils.requireNotBlank;
import static io.github.malonetalk.utils.RequestAssertUtils.requireNotEmpty;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.metric.MetricSqlCompiler;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.bo.MetricExecutionRequestBo;
import io.github.malonetalk.model.bo.MetricResolutionBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.MetricChoiceConverter;
import io.github.malonetalk.model.converter.MetricConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.asset.MetricExecutionService;
import io.github.malonetalk.service.asset.QueryPreviewService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.semantic.JoinPathService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MetricExecutionServiceImpl implements MetricExecutionService {
    private final MetricClarificationService clarification;
    private final MetricDefinitionService definitions;
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final JoinPathService paths;
    private final QueryPreviewService previews;
    private final MetricConverter converter;
    private final MetricChoiceConverter choices;

    @Override
    public ToolResultBo execute(
            DatasourcePo datasource, MetricExecutionRequestBo request, ToolCallContext context) {
        // 显式传 key 也不能跳过用户尚未确认的口径。
        clarification.requireResolved(context);
        requireNotEmpty(request.metricKeys(), "metric_keys 不能为空");
        var keys = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (String key : request.metricKeys()) {
            if (!keys.add(requireNotBlank(key, "指标 key 不能为空")) || keys.size() > 32)
                throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                        .message("一次最多查询 32 个不重复的指标")
                        .toException();
        }
        var user = permissions.user(context.userId());
        // 编译定义、路径和附加字段共享同一权限范围，执行时仍由 SQL 入口重新授权。
        var scope = dataPermissions.loadScope(user, datasource.getId());
        var batch =
                definitions.resolveAuthorizedBatch(datasource.getId(), request.metricKeys(), scope);
        var resolved = batch.resolutions();
        // 比对、编译和证据均使用同一批定义，确认后若倍率、时间列或任一依赖改变则整批拒绝。
        var versions = resolved.stream().map(choices::toChoice).toList();
        clarification.requireConfirmed(context, datasource.getId(), versions);
        var sources = resolved.stream().map(MetricResolutionBo::tableName).distinct().toList();
        if (sources.stream().anyMatch(Optional::isEmpty))
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("请先配置指标来源表")
                    .toException();
        if (sources.size() != 1)
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("不同来源表的指标请分别查询")
                    .toException();
        var base = sources.get(0).orElseThrow();
        var targets = targetTables(base, request);
        var plan =
                targets.isEmpty()
                        ? new JoinPathResultBo.Resolved(List.of(), batch.columns())
                        : paths.resolveUnique(datasource, base, targets, scope, batch.columns());
        var metrics = resolved.stream().flatMap(r -> r.metrics().stream()).distinct().toList();
        var roots = resolved.stream().map(r -> r.root().getMetricKey()).toList();
        var sql =
                new MetricSqlCompiler(datasource.getType(), base, plan.columns(), plan.joins())
                        .compile(request, roots, metrics);
        // 与普通查询共用执行时授权、JOIN 复核、取消及快照发布边界。
        List<MetricUse> references = new ArrayList<>();
        for (int i = 0; i < resolved.size(); i++) {
            references.addAll(
                    converter.metricUses(
                            resolved.get(i), versions.get(i), "EXECUTED", request.comparison()));
        }
        return previews.preview(datasource, sql, context, references);
    }

    private List<String> targetTables(String base, MetricExecutionRequestBo request) {
        var fields = new ArrayList<>(request.dimensions());
        for (var filter : request.filters()) {
            requireNonNull(filter, "过滤条件不能为空");
            fields.add(filter.field());
        }
        var targets = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (String field : fields) {
            requireNotBlank(field, "字段不能为空");
            int dot = field.indexOf('.');
            if (dot > 0 && !field.substring(0, dot).equalsIgnoreCase(base))
                targets.add(field.substring(0, dot));
        }
        return List.copyOf(targets);
    }
}
