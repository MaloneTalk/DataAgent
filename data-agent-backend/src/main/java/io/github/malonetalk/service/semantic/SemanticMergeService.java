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

import io.github.malonetalk.model.bo.ColumnPromptResponse;
import io.github.malonetalk.model.bo.TablePromptResponse;
import io.github.malonetalk.model.po.DatasourcePo;
import java.util.List;

/** 语义提示合并业务契约；实现与事务边界位于 impl 包。 */
public interface SemanticMergeService {

    /** 合并指定领域中当前用户可见的表和关联关系提示。 */
    List<TablePromptResponse> listVisibleTablesByDomains(
            DatasourcePo datasource, List<String> domains);

    /** 组合指定数据源的物理字段与语义信息。 */
    List<ColumnPromptResponse> getTableSchema(DatasourcePo datasource, String tableName);
}
