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
package io.github.malonetalk.service.asset;

import io.agentscope.core.message.Msg;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import java.util.List;
import java.util.function.Consumer;

/** 可信查询结果业务契约；实现与事务边界位于 impl 包。 */
public interface QueryResultService {

    /**
     * 按 Result ID 优先读取外部快照，缺失时兼容解析 messages 中的旧内联结果。
     * 校验当前会话归属、有效期、来源数据源及表列权限，拒绝截断结果，返回包含完整已保存数据行的快照。
     */
    QuerySnapshotBo resolve(String resultId, List<Msg> messages, ToolCallContext context);

    /**
     * 按与普通 resolve 相同的归属和数据权限规则解析结果，在读取数据行之前调用 beforeLoad。
     * 回调接收不含数据行的授权描述，可据行数等约束拒绝读取；回调抛出异常时不加载完整结果。
     */
    QuerySnapshotBo resolve(
            String resultId,
            List<Msg> messages,
            ToolCallContext context,
            Consumer<QuerySnapshotBo> beforeLoad);

    /**
     * 解析当前会话的外部或旧内联结果并重新校验来源权限，返回 SQL、来源、行数和有效期等描述。
     * 不加载数据行；与完整解析一样拒绝越权、缺失及截断结果，供报告来源追溯使用。
     */
    QuerySnapshotBo resolveMetadata(String resultId, List<Msg> messages, ToolCallContext context);
}
