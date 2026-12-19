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
package io.github.malonetalk.service.provenance.impl;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.common.ToolCallConstants;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.helper.provenance.SqlLineageHelper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.AnswerProvenanceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DatasourceUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.PythonUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.SqlUse;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.TableUse;
import io.github.malonetalk.model.bo.ChatStreamEvent;
import io.github.malonetalk.model.bo.ChatStreamEvent.ToolCallInfo;
import io.github.malonetalk.model.bo.ChatStreamEvent.ToolResultInfo;
import io.github.malonetalk.model.bo.MetricToolMetadataBo;
import io.github.malonetalk.model.bo.PythonToolMetadataBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.SqlToolMetadataBo;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.asset.ResultAccessService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.utils.LogValueUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 从工具事件构建并合并回答证据；持久化和会话授权由调用服务负责。 */
@Component
@Slf4j
@RequiredArgsConstructor
public class AnswerProvenanceHelper {
    private final SemanticMetadataQueryService semanticMetadata;
    private static final Set<String> TOOLS =
            Set.of(
                    ToolCallConstants.PREVIEW_DATA,
                    ToolCallConstants.QUERY_METRICS,
                    ToolCallConstants.LEGACY_EXECUTE_SQL,
                    "export_table",
                    "get_metric_caliber",
                    "execute_python");
    private final ObjectMapper objectMapper;
    private final SqlLineageHelper lineageExtractor;
    private final ResultSnapshotService snapshots;
    private final ResultAccessService access;

    /** 按调用 ID 关联工具输入与结果并合并已有证据；没有数据工具调用且无旧证据时返回 empty。 */
    public Optional<AnswerProvenanceBo> build(
            String sessionId,
            int userId,
            List<ChatStreamEvent> events,
            String status,
            Optional<AnswerProvenanceBo> previous) {
        Map<String, ToolCallInfo> calls = new LinkedHashMap<>();
        Map<String, ToolResultInfo> results = new LinkedHashMap<>();
        for (ChatStreamEvent event : events) {
            Optional.ofNullable(event.toolCall()).ifPresent(call -> calls.put(call.id(), call));
            Optional.ofNullable(event.toolResult())
                    .ifPresent(result -> results.put(result.id(), result));
        }
        if (previous.isEmpty()
                && calls.values().stream().noneMatch(call -> TOOLS.contains(call.name()))) {
            return Optional.empty();
        }
        var evidence = new Evidence();
        for (ToolCallInfo call : calls.values()) {
            var result = Optional.ofNullable(results.get(call.id()));
            if ("get_metric_caliber".equals(call.name())) {
                metadata(result, MetricToolMetadataBo.class)
                        .map(MetricToolMetadataBo::metrics)
                        .ifPresent(
                                uses ->
                                        uses.forEach(
                                                use ->
                                                        evidence.metrics.add(
                                                                use.withCallId(call.id()))));
            }
            switch (call.name()) {
                case ToolCallConstants.PREVIEW_DATA,
                        ToolCallConstants.QUERY_METRICS,
                        ToolCallConstants.LEGACY_EXECUTE_SQL ->
                        evidence.addSql(
                                call,
                                sqlMetadata(
                                        call.name(), result, sessionId, userId, evidence.warnings));
                case "export_table" ->
                        evidence.addExport(
                                call,
                                sqlMetadata(
                                        call.name(), result, sessionId, userId, evidence.warnings));

                case "execute_python" -> {
                    evidence.pythonExecutions.add(pythonExecution(call, result));
                    result.map(ToolResultInfo::metadata)
                            .filter(
                                    value ->
                                            Boolean.TRUE.equals(value.get("success"))
                                                    && !value.containsKey(
                                                            QuerySnapshotBo.METADATA_KEY))
                            .ifPresent(ignored -> evidence.warnings.add("历史 Python 执行未记录查询结果引用"));
                }
                default -> {}
            }
        }
        var current = evidence.toResponse(status);
        return Optional.of(previous.map(old -> merge(old, current)).orElse(current));
    }

    /**
     * 新结果只从同会话、同用户的私有描述还原 SQL 和执行时列授权，不把它们回填工具事件。
     * 中断后仍可保存已发布证据，因此不继承本轮取消信号；缺失或不可访问的引用降级为未确认。
     */
    private Optional<QuerySnapshotBo> sqlMetadata(
            String toolName,
            Optional<ToolResultInfo> result,
            String sessionId,
            int userId,
            List<String> warnings) {
        var completed =
                result.filter(value -> !value.suspended())
                        .filter(value -> !Boolean.FALSE.equals(value.metadata().get("success")));
        var resultId =
                completed
                        .map(ToolResultInfo::metadata)
                        .map(
                                value ->
                                        value.get(QuerySnapshotBo.METADATA_KEY)
                                                        instanceof Map<?, ?> reference
                                                ? reference.get("resultId")
                                                : value.get("resultId"))
                        .filter(String.class::isInstance)
                        .map(String.class::cast)
                        .filter(value -> !value.isBlank());
        // 无结果引用的历史事件沿用旧协议；已有引用读取失败时绝不回退到事件携带的 SQL。
        if (resultId.isEmpty()) {
            // 指标执行自引入起就使用外部快照，不接受工具事件自报的执行结果。
            if (ToolCallConstants.QUERY_METRICS.equals(toolName)) return Optional.empty();
            return metadata(completed, SqlToolMetadataBo.class)
                    .map(source -> QuerySnapshotBo.builder().source(source).build());
        }
        try {
            var stored =
                    snapshots.requireAccessible(
                            sessionId, resultId.orElseThrow(), AccessScope.ownedBy(userId));
            var snapshot = snapshots.describe(stored);
            // 归属检查不包含当前来源权限。撤权后不得把口径、SQL 和血缘复制进回答证据。
            access.requireEvidenceAccess(snapshot, userId);
            return Optional.of(snapshot);
        } catch (BusinessException exception) {
            switch (exception.getErrorCode()) {
                case RESOURCE_NOT_FOUND,
                        FORBIDDEN,
                        UNAUTHORIZED,
                        BAD_REQUEST,
                        SQL_NOT_ALLOWED,
                        SQL_SYNTAX_UNSUPPORTED,
                        UNSUPPORTED_DATASOURCE_TYPE -> {
                    log.warn(
                            "Execution evidence unavailable: userId={}, sessionId={}, resultId={},"
                                    + " reason={}",
                            LogValueUtils.identifier(userId),
                            LogValueUtils.identifier(sessionId),
                            LogValueUtils.identifier(resultId.orElseThrow()),
                            exception.getErrorCode());
                    warnings.add("查询结果快照不可访问，未确认执行证据");
                    return Optional.empty();
                }
                default -> throw exception;
            }
        }
    }

    private <T> Optional<T> metadata(Optional<ToolResultInfo> result, Class<T> type) {
        // AgentScope persists metadata as maps; decode it once before evidence construction.
        return result.map(ToolResultInfo::metadata)
                .map(value -> objectMapper.convertValue(value, type));
    }

    private Optional<String> input(ToolCallInfo call, String name) {
        return Optional.ofNullable(call.input().get(name)).map(Object::toString);
    }

    private PythonUse pythonExecution(ToolCallInfo call, Optional<ToolResultInfo> result) {
        String status = "UNCONFIRMED";
        if (result.isPresent()) {
            boolean success =
                    metadata(result, PythonToolMetadataBo.class)
                            .map(PythonToolMetadataBo::success)
                            .orElse(false);
            status = success ? "SUCCESS" : "FAILED";
        }
        return new PythonUse(call.id(), input(call, "code").orElse(null), status);
    }

    private class Evidence {
        private final List<DatasourceUse> datasources = new ArrayList<>();
        private final List<SqlUse> sqlExecutions = new ArrayList<>();
        private final List<MetricUse> metrics = new ArrayList<>();
        private final List<PythonUse> pythonExecutions = new ArrayList<>();
        private final List<TableUse> tables = new ArrayList<>();
        private final List<String> warnings = new ArrayList<>();
        private final Map<Integer, List<TableInfo>> tableCache = new LinkedHashMap<>();
        private final Map<Integer, List<ColumnInfo>> columnCache = new LinkedHashMap<>();

        /** 按结果引用导出仅复用来源血缘，不计为新 SQL 查询；旧版 SQL 导出保留历史语义。 */
        private void addExport(ToolCallInfo call, Optional<QuerySnapshotBo> metadata) {
            if (input(call, "result_id").isEmpty()) {
                addSql(call, metadata);
                return;
            }
            metadata.map(QuerySnapshotBo::source)
                    .filter(value -> value.executedSql() != null)
                    .ifPresent(value -> addLineage(value.executedSql(), value));
        }

        private void addSql(ToolCallInfo call, Optional<QuerySnapshotBo> metadata) {
            // 只有成功发布且当前可访问的快照能证明口径被执行，不从工具入参推断。
            if (ToolCallConstants.QUERY_METRICS.equals(call.name())) {
                metadata.map(QuerySnapshotBo::metricReferences)
                        .ifPresent(
                                uses ->
                                        uses.forEach(
                                                use -> metrics.add(use.withCallId(call.id()))));
            }
            // 指标工具没有 SQL 入参，血缘从已校验归属的私有快照还原。
            var sql =
                    ToolCallConstants.QUERY_METRICS.equals(call.name())
                            ? metadata.map(QuerySnapshotBo::originalSql)
                            : input(call, "sql");
            var execution =
                    metadata.map(QuerySnapshotBo::source)
                            .filter(value -> value.executedSql() != null);
            sqlExecutions.add(
                    SqlUse.builder()
                            .callId(call.id())
                            .sql(sql.orElse(null))
                            .executedSql(execution.map(SqlToolMetadataBo::executedSql).orElse(null))
                            .status(execution.isPresent() ? "SUCCESS" : "UNCONFIRMED")
                            .returnedRows(
                                    execution.map(SqlToolMetadataBo::returnedRows).orElse(null))
                            .truncated(
                                    execution
                                            .map(value -> Boolean.TRUE.equals(value.truncated()))
                                            .orElse(null))
                            .build());
            execution.ifPresent(value -> addLineage(sql.orElse(""), value));
        }

        private void addLineage(String sql, SqlToolMetadataBo metadata) {
            datasources.add(
                    new DatasourceUse(
                            metadata.datasourceId(),
                            metadata.datasourceName(),
                            metadata.databaseName()));
            var datasourceId = Optional.ofNullable(metadata.datasourceId());
            if (datasourceId.isEmpty()) return;
            var snapshot = Optional.ofNullable(metadata.authorizedColumns());
            if (snapshot.isEmpty()) {
                warnings.add("SQL 缺少执行时的列授权快照，未生成表列证据");
                return;
            }
            var authorizedColumns = snapshot.get();
            var allTables =
                    tableCache.computeIfAbsent(datasourceId.get(), semanticMetadata::tables);
            var allColumns =
                    columnCache.computeIfAbsent(datasourceId.get(), semanticMetadata::columns);
            var visibleTables =
                    allTables.stream()
                            .filter(
                                    table ->
                                            authorizedColumns.containsKey(
                                                    normalizeIdentifier(table.getTableName())))
                            .toList();
            var visibleColumns =
                    allColumns.stream()
                            .filter(
                                    column ->
                                            authorizedColumns
                                                    .getOrDefault(
                                                            normalizeIdentifier(
                                                                    column.getTableName()),
                                                            Set.of())
                                                    .contains(
                                                            normalizeIdentifier(
                                                                    column.getColumnName())))
                            .toList();
            var lineage = lineageExtractor.extract(sql, visibleTables, visibleColumns);
            tables.addAll(lineage.tables());
            warnings.addAll(lineage.warnings());
        }

        private AnswerProvenanceBo toResponse(String status) {
            return AnswerProvenanceBo.builder()
                    .status(status)
                    .datasources(distinct(datasources))
                    .sqlExecutions(sqlExecutions)
                    .metricReferences(distinct(metrics))
                    .pythonExecutions(pythonExecutions)
                    .tables(mergeTables(tables))
                    .warnings(distinct(warnings))
                    .build();
        }
    }

    private AnswerProvenanceBo merge(AnswerProvenanceBo old, AnswerProvenanceBo next) {
        return AnswerProvenanceBo.builder()
                .status(next.status())
                .datasources(mergeDistinct(old.datasources(), next.datasources()))
                .sqlExecutions(mergeDistinct(old.sqlExecutions(), next.sqlExecutions()))
                .metricReferences(mergeDistinct(old.metricReferences(), next.metricReferences()))
                .pythonExecutions(mergeDistinct(old.pythonExecutions(), next.pythonExecutions()))
                .tables(
                        mergeTables(
                                Stream.concat(old.tables().stream(), next.tables().stream())
                                        .toList()))
                .warnings(mergeDistinct(old.warnings(), next.warnings()))
                .build();
    }

    private static <T> List<T> distinct(List<T> values) {
        return values.stream().distinct().toList();
    }

    private static <T> List<T> mergeDistinct(List<T> oldValues, List<T> newValues) {
        return distinct(Stream.concat(oldValues.stream(), newValues.stream()).toList());
    }

    private static List<TableUse> mergeTables(List<TableUse> tables) {
        Map<String, TableUse> merged = new LinkedHashMap<>();
        for (TableUse table : tables) {
            merged.merge(
                    table.name().toLowerCase(Locale.ROOT),
                    table,
                    (old, next) ->
                            new TableUse(
                                    old.name(),
                                    next.objectType() == null
                                            ? old.objectType()
                                            : next.objectType(),
                                    old.domain(),
                                    old.description(),
                                    mergeDistinct(old.columns(), next.columns())));
        }
        return new ArrayList<>(merged.values());
    }
}
