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

import io.github.malonetalk.model.bo.ResultExportAttachmentBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.po.TableExport;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** 统一新快照附件与历史导出的展示结构，保留两种标识和下载路径的差别。 */
@Component
public class TableExportConverter {
    /** 新附件复用来源 resultId，下载地址携带快照所属会话。 */
    public TableExportResponse fromSnapshot(
            ResultSnapshotMetadataBo metadata, ResultExportAttachmentBo attachment) {
        String resultId = metadata.resultId();
        return TableExportResponse.builder()
                .id(resultId)
                .resultId(resultId)
                .title(attachment.title())
                .rowCount(metadata.snapshot().result().totalRows())
                .sessionId(metadata.sessionId())
                .createTime(attachment.createdAt())
                .format(attachment.format())
                .legacy(false)
                .downloadUrl(
                        "/api/results/"
                                + resultId
                                + "/download?format="
                                + attachment.format()
                                + "&sessionId="
                                + URLEncoder.encode(metadata.sessionId(), StandardCharsets.UTF_8))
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
