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
package io.github.malonetalk.model.converter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.SqlExecutionBo;
import io.github.malonetalk.model.bo.SqlToolMetadataBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.DatasourcePo;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 转换持久化快照和历史工具 metadata；结果描述与数据行分开还原，便于调用方先完成授权。 */
@Component
@RequiredArgsConstructor
public class ResultSnapshotConverter {
    private final ObjectMapper objectMapper;

    /** 受限查询的执行模板含权限列名，报告和证据只显示提示。 */
    public static String displaySql(String executedSql, boolean rowFiltered) {
        return rowFiltered ? "-- 已应用行级权限" : executedSql;
    }

    private SqlToolMetadataBo toSqlMetadata(DatasourcePo datasource, SqlExecutionBo execution) {
        var result = execution.result();
        return SqlToolMetadataBo.builder()
                .datasourceId(datasource.getId())
                .datasourceName(datasource.getName())
                .databaseName(datasource.getDatabaseName())
                .executedSql(execution.executedSql())
                .authorizedColumns(execution.authorizedColumns())
                .rowScopeVersion(1)
                .rowScopeHash(execution.rowScopeHash())
                .returnedRows(result.rows().size())
                .truncated(result.truncated())
                .build();
    }

    /** 用查询结果、执行时的授权范围和指标引用组装私有快照，供后续重验。 */
    public QuerySnapshotBo querySnapshot(
            DatasourcePo datasource,
            String sql,
            SqlExecutionBo execution,
            List<MetricUse> metricReferences) {
        var result = execution.result();
        List<Map<String, Object>> rows = result.rows().stream().map(this::jsonRow).toList();
        return QuerySnapshotBo.builder()
                .resultId(UUID.randomUUID().toString())
                .originalSql(sql)
                .source(toSqlMetadata(datasource, execution))
                .metricReferences(metricReferences)
                .result(
                        new QueryResult(
                                result.columns(), rows, result.totalRows(), result.truncated()))
                .queriedAt(Instant.now().toString())
                .build();
    }

    private Map<String, Object> jsonRow(Map<String, Object> row) {
        Map<String, Object> converted = new LinkedHashMap<>();
        row.forEach(
                (field, value) ->
                        converted.put(
                                field,
                                value == null
                                                || value instanceof String
                                                || value instanceof Number
                                                || value instanceof Boolean
                                        ? value
                                        : value.toString()));
        return converted;
    }

    /** 工具上下文只携带来源摘要；完整 SQL 和列授权保留在私有快照中，供后续追溯与权限重验。 */
    public Map<String, Object> toPublicMetadata(SqlToolMetadataBo metadata) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("datasourceId", metadata.datasourceId());
        result.put("datasourceName", metadata.datasourceName());
        result.put("databaseName", metadata.databaseName());
        result.put("returnedRows", metadata.returnedRows());
        result.put("truncated", metadata.truncated());
        return result;
    }

    /** 生成不含数据行的文件描述，保留后续权限重验和派生结果所需的来源信息。 */
    public ResultSnapshotMetadataBo toMetadata(
            QuerySnapshotBo snapshot, ToolCallContext context, long bytes) {
        var result = snapshot.result();
        var descriptor =
                snapshot.toBuilder()
                        .result(
                                new QueryResult(
                                        result.columns(),
                                        List.of(),
                                        result.totalRows(),
                                        result.truncated()))
                        .build();
        return ResultSnapshotMetadataBo.builder()
                .resultId(snapshot.resultId())
                .userId(context.userId())
                .sessionId(context.sessionId())
                .snapshot(descriptor)
                .byteSize(bytes)
                .build();
    }

    /** 从文件描述还原不含数据行的快照，供归属和来源权限校验。 */
    public QuerySnapshotBo toSnapshot(ResultSnapshotMetadataBo metadata) {
        return metadata.snapshot();
    }

    /** 还原历史会话的结果描述并补齐旧版来源信息，不反序列化内联数据行。 */
    public QuerySnapshotBo toLegacyMetadata(Map<?, ?> reference, Map<String, Object> toolMetadata) {
        var snapshot =
                objectMapper.convertValue(withoutInlineRows(reference), QuerySnapshotBo.class);
        var source =
                Optional.ofNullable(snapshot.source())
                        .orElseGet(
                                () -> {
                                    var metadata = new LinkedHashMap<>(toolMetadata);
                                    metadata.remove(QuerySnapshotBo.METADATA_KEY);
                                    return objectMapper.convertValue(
                                            metadata, SqlToolMetadataBo.class);
                                });
        return snapshot.toBuilder().source(source).build();
    }

    /** 为已授权的历史快照还原内联数据行；调用方必须先完成授权和加载前校验。 */
    public QuerySnapshotBo withLegacyRows(QuerySnapshotBo metadata, Map<?, ?> reference) {
        return metadata.toBuilder()
                .result(objectMapper.convertValue(reference.get("result"), QueryResult.class))
                .build();
    }

    private Map<?, ?> withoutInlineRows(Map<?, ?> snapshot) {
        Map<Object, Object> metadata = new LinkedHashMap<>(snapshot);
        if (snapshot.get("result") instanceof Map<?, ?> result) {
            Map<Object, Object> summary = new LinkedHashMap<>(result);
            summary.put("rows", List.of());
            metadata.put("result", summary);
        }
        return metadata;
    }
}
