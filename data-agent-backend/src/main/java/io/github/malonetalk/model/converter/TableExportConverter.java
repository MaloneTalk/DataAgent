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

import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultExportAttachmentBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.po.TableExport;
import io.github.malonetalk.utils.ResultDownloadUrlUtils;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** 统一新快照附件与历史导出的展示结构，保留两种标识和下载路径的差别。 */
@Component
public class TableExportConverter {
    /** 新附件复用来源 resultId，下载地址携带快照所属会话。 */
    public TableExportResponse fromSnapshot(
            ResultSnapshotMetadataBo metadata, ResultExportAttachmentBo attachment) {
        return fromSnapshot(
                metadata.resultId(),
                metadata.sessionId(),
                metadata.snapshot().result().totalRows(),
                attachment);
    }

    /** 新发布的附件直接使用已经验证过的快照描述，避免重复读取元信息。 */
    public TableExportResponse fromSnapshot(
            QuerySnapshotBo snapshot, String sessionId, ResultExportAttachmentBo attachment) {
        return fromSnapshot(
                snapshot.resultId(), sessionId, snapshot.result().totalRows(), attachment);
    }

    private TableExportResponse fromSnapshot(
            String resultId, String sessionId, int rowCount, ResultExportAttachmentBo attachment) {
        return TableExportResponse.builder()
                .id(resultId)
                .resultId(resultId)
                .title(attachment.title())
                .rowCount(rowCount)
                .sessionId(sessionId)
                .createTime(attachment.createdAt())
                .format(attachment.format())
                .legacy(false)
                .downloadUrl(
                        ResultDownloadUrlUtils.resultDownload(
                                sessionId, resultId, attachment.format()))
                .build();
    }

    /** 历史记录只暴露原下载入口，不能将独立导出 ID 当作结果快照。 */
    public TableExportResponse fromLegacy(TableExport record) {
        return TableExportResponse.builder()
                .id(record.getId())
                .title(record.getTitle())
                .rowCount(record.getRowCount())
                .sessionId(record.getSessionId())
                .createTime(record.getCreateTime())
                .format("csv")
                .legacy(true)
                .downloadUrl(
                        "/api/table-exports/"
                                + record.getId()
                                + "/download?sessionId="
                                + URLEncoder.encode(record.getSessionId(), StandardCharsets.UTF_8))
                .build();
    }
}
