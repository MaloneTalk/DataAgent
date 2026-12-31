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
package io.github.malonetalk.model.vo;

import io.github.malonetalk.model.bo.RelationWorkspaceTableResponse;
import java.util.List;

/** 关系工作区 HTTP 响应，节点使用统一分页展示结构。 */
public record RelationWorkspaceVo(
        BatchQueryVo<RelationWorkspaceTableResponse> nodes, List<LogicalTableRelationVo> relations)
        implements BaseVo {}
