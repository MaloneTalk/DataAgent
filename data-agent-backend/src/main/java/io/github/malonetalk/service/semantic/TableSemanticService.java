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
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import io.github.malonetalk.model.dto.TableSemanticUpdateRequest;
import java.util.List;

/** 表语义业务契约；实现与事务边界位于 impl 包。 */
public interface TableSemanticService {

    /** 按用户可见范围分页查询表语义，并补充业务键有效性。 */
    PageResponse<TableSemanticResponse> getTablePage(TableSemanticPageQuery query);

    /** 读取当前用户可见的表名。 */
    List<String> listTableNames(Integer datasourceId);

    /** 读取当前用户可见表对应的领域名称。 */
    List<String> listAvailableDomains(Integer datasourceId);

    /** 读取指定领域内合并后的表语义提示。 */
    List<TablePromptResponse> listMergedTablesByDomains(Integer datasourceId, List<String> domains);

    /** 在数据源写锁保护下更新表描述、领域及业务键等语义。 */
    void updateTableSemantic(TableSemanticUpdateRequest request);

    /** 恢复指定表的语义信息，保留物理结构。 */
    void resetTableSemantic(Integer datasourceId, String tableName);

    /** 批量恢复指定表的语义信息并返回实际处理数量。 */
    int resetTableSemantics(Integer datasourceId, List<String> tableNames);
}
