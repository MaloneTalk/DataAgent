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

import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolResultBlock;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.UserContextBo;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** 可信查询结果业务契约；实现与事务边界位于 impl 包。 */
public interface QueryResultService {

    /** 解析并授权当前会话的结果引用；需要加载行时先执行读取前约束。 */
    QuerySnapshotBo resolve(String resultId, List<Msg> messages, ToolCallContext context);

    /** 解析并授权当前会话的结果引用；需要加载行时先执行读取前约束。 */
    QuerySnapshotBo resolve(
            String resultId,
            List<Msg> messages,
            ToolCallContext context,
            Consumer<QuerySnapshotBo> beforeLoad);

    /** 重新校验来源权限并返回结果描述，不加载完整数据行。 */
    QuerySnapshotBo resolveMetadata(String resultId, List<Msg> messages, ToolCallContext context);

    /** 校验快照归属和当前数据权限后选择附件；省略格式时沿用 Python 原始输出或 CSV。 */
    Path resolveDownload(String resultId, Optional<String> format, UserContextBo user);

    /** 在当前会话的成功工具消息中查找指定结果引用。 */
    ToolResultBlock find(String resultId, String metadataKey, List<Msg> messages);
}
