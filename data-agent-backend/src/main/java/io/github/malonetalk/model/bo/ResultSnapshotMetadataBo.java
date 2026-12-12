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
package io.github.malonetalk.model.bo;

import java.time.LocalDateTime;
import lombok.Builder;

/**
 * 快照目录中的 metadata.json；只保存归属、来源和有效期，数据行独立存放。
 *
 * @param snapshot 不包含数据行的描述，记录 SQL、授权列和上游结果引用
 * @param byteSize rows.jsonl 的字节数，不包含附加导出文件
 * @param outputFormat Python 创建快照时生成的初始文件格式；无初始附件时为空
 * @param expiresAt 快照和附件共用的过期时间，派生结果不得延长来源有效期
 */
@Builder(toBuilder = true)
public record ResultSnapshotMetadataBo(
        String resultId,
        Integer userId,
        String sessionId,
        QuerySnapshotBo snapshot,
        long byteSize,
        String outputFormat,
        LocalDateTime expiresAt) {}
