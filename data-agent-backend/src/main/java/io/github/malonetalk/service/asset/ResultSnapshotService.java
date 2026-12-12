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

import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 结果快照业务契约；实现与事务边界位于 impl 包。 */
public interface ResultSnapshotService {

    /** 发布完整结果快照，数据和元信息全部存文件，发布失败时清理未完成目录。 */
    Map<String, Object> save(QuerySnapshotBo snapshot, ToolCallContext context);

    /** 发布快照及可选的 Python 导出附件，两者共享有效期。 */
    Map<String, Object> save(
            QuerySnapshotBo snapshot, ToolCallContext context, Optional<Path> exportFile);

    /** 一并发布完整快照和 CSV，供超过聊天展示范围的 Python 结果使用；调用方先校验导出权限。 */
    Map<String, Object> saveWithCsv(QuerySnapshotBo snapshot, ToolCallContext context);

    /** 按结果 ID 和调用上下文查找本人会话的有效快照描述；不存在返回 empty。 */
    Optional<QuerySnapshotBo> findMetadata(String resultId, ToolCallContext context);

    /** 解析有效快照的元数据，并携带实际到期时间。 */
    QuerySnapshotBo describe(ResultSnapshotMetadataBo metadata);

    /** 按已判定的访问范围读取有效快照描述；不存在、越权或过期时拒绝。 */
    ResultSnapshotMetadataBo requireAccessible(String resultId, AccessScope scope);

    /** 枚举已发布且未过期的快照描述，不读取数据行；调用方必须按访问范围过滤。 */
    List<ResultSnapshotMetadataBo> listAvailable();

    /** 清理过期快照及未发布的孤立目录，包括元信息、数据行和导出附件。 */
    void cleanExpired();
}
