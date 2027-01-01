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
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.converter.McpServerConverter;
import io.github.malonetalk.model.dto.McpServerRequest;
import io.github.malonetalk.model.vo.ListVo;
import io.github.malonetalk.model.vo.McpServerResponse;
import io.github.malonetalk.model.vo.ScalarVo;
import io.github.malonetalk.service.mcp.McpServerService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
@RequestMapping("/api/mcp-server")
public class McpServerController {

    private final McpServerService mcpServerService;
    private final McpServerConverter mcpServerConverter;

    @GetMapping
    @RequirePermission(PermissionEnum.SYS_MCP_READ)
    public ListVo<McpServerResponse> findAll() {
        List<McpServerResponse> responses =
                mcpServerService.findAll().stream().map(mcpServerConverter::toResponse).toList();
        return new ListVo<>(responses);
    }

    @GetMapping("/{id}")
    @RequirePermission(PermissionEnum.SYS_MCP_READ)
    public McpServerResponse findById(@PathVariable Integer id) {
        return mcpServerConverter.toResponse(mcpServerService.requireById(id));
    }

    @PostMapping
    @RequirePermission(value = PermissionEnum.SYS_MCP_UPDATE, secondFactorSensitive = true)
    public McpServerResponse save(@Valid @RequestBody McpServerRequest request) {
        return mcpServerConverter.toResponse(mcpServerService.create(request));
    }

    @PutMapping("/{id}")
    @RequirePermission(value = PermissionEnum.SYS_MCP_UPDATE, secondFactorSensitive = true)
    public McpServerResponse update(
            @PathVariable Integer id, @Valid @RequestBody McpServerRequest request) {
        return mcpServerConverter.toResponse(mcpServerService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(value = PermissionEnum.SYS_MCP_UPDATE, secondFactorSensitive = true)
    public ScalarVo<Boolean> deleteById(@PathVariable Integer id) {
        mcpServerService.deleteById(id);
        return new ScalarVo<>(true);
    }

    @PutMapping("/{id}/enable")
    @RequirePermission(value = PermissionEnum.SYS_MCP_SET_STATUS, secondFactorSensitive = true)
    public ScalarVo<Boolean> enable(@PathVariable Integer id) {
        mcpServerService.updateStatus(id, Status.ACTIVE);
        return new ScalarVo<>(true);
    }

    @PutMapping("/{id}/disable")
    @RequirePermission(value = PermissionEnum.SYS_MCP_SET_STATUS, secondFactorSensitive = true)
    public ScalarVo<Boolean> disable(@PathVariable Integer id) {
        mcpServerService.updateStatus(id, Status.INACTIVE);
        return new ScalarVo<>(true);
    }

    @GetMapping("/status/{status}")
    @RequirePermission(PermissionEnum.SYS_MCP_READ)
    public ListVo<McpServerResponse> findByStatus(@PathVariable String status) {
        List<McpServerResponse> responses =
                mcpServerService.findByStatus(status).stream()
                        .map(mcpServerConverter::toResponse)
                        .toList();
        return new ListVo<>(responses);
    }
}
