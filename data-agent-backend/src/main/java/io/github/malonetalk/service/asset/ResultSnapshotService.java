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
package io.github.malonetalk.service.asset;

import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.po.ResultSnapshotPo;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

/** 结果快照业务契约；实现与事务边界位于 impl 包。 */
public interface ResultSnapshotService {

    /** 发布完整结果快照；记录保存失败时补偿清理新建文件，导出文件与快照共享有效期。 */
    Map<String, Object> save(QuerySnapshotBo snapshot, ToolCallContext context);

    /** 发布完整结果快照；记录保存失败时补偿清理新建文件，导出文件与快照共享有效期。 */
    Map<String, Object> save(
            QuerySnapshotBo snapshot, ToolCallContext context, Optional<Path> exportFile);

    /** 按结果 ID 和调用上下文查找本人会话的有效快照描述；不存在返回 empty。 */
    Optional<QuerySnapshotBo> findMetadata(String resultId, ToolCallContext context);

    /** 解析有效快照的元数据，并携带实际到期时间。 */
    QuerySnapshotBo describe(ResultSnapshotPo record);

    /** 读取指定用户拥有的有效结果；不存在、越权或过期时拒绝。 */
    ResultSnapshotPo requireOwned(String resultId, int userId);

    /** 清理过期结果和孤立文件；文件清理成功后才删除元数据。 */
    void cleanExpired();
}
