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
package io.github.malonetalk.service.tool;

import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import java.util.List;
import java.util.Optional;

/** 问数工具的授权语义目录和业务词检索。 */
public interface SemanticSearchService {
    /**
     * 在本次会话可读的表中检索，省略检索词时浏览目录。
     * @param datasourceId 当前数据源
     * @param domains 领域过滤，空列表不限
     * @param hint 业务关键词
     * @param topK 返回表数，检索时默认 5，最多 20
     * @param context 可信会话和用户身份
     * @return 可见表定义或带命中依据的候选摘要
     */
    ToolResultBo tables(
            Integer datasourceId,
            List<String> domains,
            Optional<String> hint,
            Optional<Integer> topK,
            ToolCallContext context);

    /**
     * 读取授权表结构和候选关联路径。
     * @param datasourceId 当前数据源
     * @param tableName 主表名
     * @param targetTables 关联目标表名，空列表表示只读主表
     * @param hint 字段关键词，省略时读取全部可见字段
     * @param topK 匹配字段数量，检索时默认 12，最多 50
     * @param context 可信会话和用户身份
     * @return 可见字段、必要键及关联方案
     */
    ToolResultBo schema(
            Integer datasourceId,
            String tableName,
            List<String> targetTables,
            Optional<String> hint,
            Optional<Integer> topK,
            ToolCallContext context);
}
