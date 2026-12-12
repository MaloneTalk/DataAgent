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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.bo.TableSemanticResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import io.github.malonetalk.model.dto.TableSemanticUpdateRequest;
import java.util.List;

/** 表语义业务契约；实现与事务边界位于 impl 包。 */
public interface TableSemanticService {

    /** 按用户可见范围分页查询表语义，并补充业务键有效性。 */
    PageResponse<TableSemanticResponse> getTablePage(
            TableSemanticPageQuery query, UserContextBo user);

    /** 读取当前用户可见的表名。 */
    List<String> listTableNames(Integer datasourceId, UserContextBo user);

    /** 读取当前用户可见表对应的领域名称。 */
    List<String> listAvailableDomains(Integer datasourceId, UserContextBo user);

    /** 读取指定领域内合并后的表语义提示。 */
    List<TablePromptResponse> listMergedTablesByDomains(Integer datasourceId, List<String> domains);

    /** 在数据源写锁保护下更新表描述、领域及业务键等语义。 */
    void updateTableSemantic(TableSemanticUpdateRequest request, UserContextBo user);

    /** 恢复物理描述、默认领域和可见性，清除粒度与业务键；物理已缺失的表删除记录。 */
    void resetTableSemantic(Integer datasourceId, String tableName, UserContextBo user);

    /** 按同一重置规则批量处理表语义，并返回实际更新或删除的记录数。 */
    int resetTableSemantics(Integer datasourceId, List<String> tableNames, UserContextBo user);
}
