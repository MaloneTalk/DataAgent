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
package io.github.malonetalk.controller;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.converter.SemanticConverter;
import io.github.malonetalk.model.dto.RelationWorkspacePageQuery;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.model.vo.RelationWorkspaceVo;
import io.github.malonetalk.service.semantic.RelationWorkspaceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/semantic/tables/relations/workspace")
@RequiredArgsConstructor
public class TableRelationWorkspaceController {
    private final UserContextHolder users;

    private final RelationWorkspaceService relationWorkspaceService;
    private final SemanticConverter converter;

    @GetMapping
    @RequirePermission(PermissionEnum.SEMANTIC_RELATION_READ)
    public RelationWorkspaceVo getWorkspace(@Valid RelationWorkspacePageQuery query) {
        return converter.toVo(
                relationWorkspaceService.getRelationWorkspace(query, users.checkAndGet()));
    }
}
