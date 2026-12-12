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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.ResultSnapshotPo;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 数据库只保存结果描述；完整数据行由结果文件存储负责，避免重复序列化到元数据库。 */
@Component
@RequiredArgsConstructor
public class ResultSnapshotConverter {
    private final ObjectMapper objectMapper;

    public ResultSnapshotPo toRecord(
            QuerySnapshotBo snapshot, ToolCallContext context, long bytes, LocalDateTime expiresAt)
            throws JsonProcessingException {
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
        ResultSnapshotPo record = new ResultSnapshotPo();
        record.setId(snapshot.resultId());
        record.setUserId(context.userId());
        record.setSessionId(context.sessionId());
        record.setMetadataJson(objectMapper.writeValueAsString(descriptor));
        record.setByteSize(bytes);
        record.setExpiresAt(expiresAt);
        record.setCreatorId((long) context.userId());
        record.setUpdaterId((long) context.userId());
        return record;
    }

    public QuerySnapshotBo toSnapshot(ResultSnapshotPo record) throws JsonProcessingException {
        return objectMapper.readValue(record.getMetadataJson(), QuerySnapshotBo.class).toBuilder()
                .expiresAt(record.getExpiresAt().toString())
                .build();
    }
}
