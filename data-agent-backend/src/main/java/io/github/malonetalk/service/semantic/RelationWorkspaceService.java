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
package io.github.malonetalk.service.semantic;

import io.github.malonetalk.model.bo.RelationWorkspaceResponse;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.RelationWorkspacePageQuery;

/** 语义关系画布查询入口，按同一用户权限范围组织表、列和边。 */
public interface RelationWorkspaceService {
    /** 返回分页表节点及两端均在本页可见的关系；空页不继续读取列和关系。 */
    RelationWorkspaceResponse getRelationWorkspace(
            RelationWorkspacePageQuery query, UserContextBo user);
}
