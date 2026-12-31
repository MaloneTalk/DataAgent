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
package io.github.malonetalk.service.mcp.impl;

import io.github.malonetalk.enums.Status;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.mapper.McpServerMapper;
import io.github.malonetalk.model.converter.McpServerConverter;
import io.github.malonetalk.model.dto.McpServerRequest;
import io.github.malonetalk.model.po.McpServer;
import io.github.malonetalk.service.mcp.McpServerService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理 MCP 配置的唯一名称、存在性与状态变更，事务内协调验证和持久化。 */
@Service
@RequiredArgsConstructor
public class McpServerServiceImpl implements McpServerService {
    private final McpServerMapper mcpServerMapper;
    private final McpServerConverter converter;

    @Override
    public List<McpServer> findAll() {
        return mcpServerMapper.selectAll();
    }

    @Override
    public McpServer requireById(Integer id) {
        return Optional.ofNullable(mcpServerMapper.selectById(id))
                .orElseThrow(
                        () ->
                                BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .message("MCP server not found.")
                                        .toException());
    }

    /** 创建时校验名称冲突并采用默认启用状态。 */
    @Transactional
    @Override
    public McpServer create(McpServerRequest request) {
        McpServer server = converter.toEntity(request);
        requireUniqueName(server.getName(), Optional.empty());
        server.setStatus(Status.ACTIVE.getCode());
        server.setCreateTime(LocalDateTime.now());
        server.setUpdateTime(LocalDateTime.now());
        requireSuccess(mcpServerMapper.insert(server), "Failed to save the MCP server.");
        return server;
    }

    /** 修改连接配置时保留既有启停状态，状态变更使用独立操作。 */
    @Transactional
    @Override
    public McpServer update(Integer id, McpServerRequest request) {
        McpServer server = converter.toEntity(request);
        McpServer existing = requireById(id);
        requireUniqueName(server.getName(), Optional.of(id));
        server.setId(id);
        server.setStatus(existing.getStatus());
        server.setUpdateTime(LocalDateTime.now());
        requireSuccess(mcpServerMapper.updateById(server), "Failed to update the MCP server.");
        return server;
    }

    @Transactional
    @Override
    public void deleteById(Integer id) {
        requireById(id);
        requireSuccess(mcpServerMapper.deleteById(id), "Failed to delete the MCP server.");
    }

    @Transactional
    @Override
    public void updateStatus(Integer id, Status status) {
        McpServer server = requireById(id);
        server.setStatus(status.getCode());
        server.setUpdateTime(LocalDateTime.now());
        requireSuccess(
                mcpServerMapper.updateById(server), "Failed to update the MCP server status.");
    }

    @Override
    public List<McpServer> findByStatus(String status) {
        return mcpServerMapper.selectByStatus(status);
    }

    private void requireUniqueName(String name, Optional<Integer> currentId) {
        Optional.ofNullable(mcpServerMapper.selectByName(name))
                .filter(server -> currentId.filter(server.getId()::equals).isEmpty())
                .ifPresent(
                        server -> {
                            throw BusinessErrorBuilder.forType(
                                            ErrorType.MCP_SERVER_NAME_ALREADY_EXISTS)
                                    .message("MCP server name already exists.")
                                    .toException();
                        });
    }

    private void requireSuccess(int affectedRows, String message) {
        if (affectedRows == 0) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message(message)
                    .toException();
        }
    }
}
