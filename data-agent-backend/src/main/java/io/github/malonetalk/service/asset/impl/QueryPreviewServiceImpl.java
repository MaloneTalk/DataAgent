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

import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import io.github.malonetalk.model.converter.ResultPreviewConverter;
import io.github.malonetalk.model.converter.ResultSnapshotConverter;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import io.github.malonetalk.service.asset.QueryPreviewService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.sql.SqlExecutionService;
import io.github.malonetalk.utils.LogValueUtils;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Publishes a bounded query result and returns its public preview. */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueryPreviewServiceImpl implements QueryPreviewService {
    private final SqlExecutionService sqlExecution;
    private final ResultSnapshotProperties properties;
    private final ResultSnapshotService snapshots;
    private final ResultSnapshotConverter converter;
    private final ResultPreviewConverter preview;

    @Override
    public ToolResultBo preview(
            DatasourcePo datasource,
            String sql,
            ToolCallContext context,
            List<MetricUse> metricReferences) {
        var execution =
                sqlExecution.executeDetailed(
                        datasource,
                        sql,
                        context,
                        properties.getMaxRows(),
                        properties.getMaxBytes());
        var metadata = converter.toSqlMetadata(datasource, execution);
        var snapshot =
                converter.querySnapshot(sql, execution.result()).toBuilder()
                        .source(metadata)
                        .metricReferences(metricReferences)
                        .build();
        var resultMetadata = converter.toPublicMetadata(metadata);
        resultMetadata.put(QuerySnapshotBo.METADATA_KEY, snapshots.save(snapshot, context));
        // 快照发布完成后只记录定位信息，不输出策略列、绑定值或 SQL。
        if (!AuthorizedSqlBo.ALL_ROWS.equals(execution.rowScopeHash())) {
            log.info(
                    "Row-filtered result saved: userId={}, sessionId={}, datasourceId={},"
                            + " resultId={}",
                    LogValueUtils.identifier(context.userId()),
                    LogValueUtils.identifier(context.sessionId()),
                    LogValueUtils.identifier(datasource.getId()),
                    LogValueUtils.identifier(snapshot.resultId()));
        }
        return new ToolResultBo(
                "Result ID: "
                        + snapshot.resultId()
                        + "\n以下仅展示前 100 行；Result ID 引用全部已保存行，展示省略不表示快照截断。\n"
                        + preview.format(snapshot.result()),
                resultMetadata);
    }
}
