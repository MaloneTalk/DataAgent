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
package io.github.malonetalk.model.converter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.SqlToolMetadataBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 转换持久化快照和历史工具 metadata；结果描述与数据行分开还原，便于调用方先完成授权。 */
@Component
@RequiredArgsConstructor
public class ResultSnapshotConverter {
    private final ObjectMapper objectMapper;

    /** 生成不含数据行的文件描述，保留后续权限重验和派生结果所需的来源信息。 */
    public ResultSnapshotMetadataBo toMetadata(
            QuerySnapshotBo snapshot,
            ToolCallContext context,
            long bytes,
            LocalDateTime expiresAt) {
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
                .expiresAt(expiresAt)
                .build();
    }

    /** 从文件描述还原快照，沿用实际到期时间，避免派生结果延长数据生命周期。 */
    public QuerySnapshotBo toSnapshot(ResultSnapshotMetadataBo metadata) {
        return metadata.snapshot().toBuilder().expiresAt(metadata.expiresAt().toString()).build();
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
