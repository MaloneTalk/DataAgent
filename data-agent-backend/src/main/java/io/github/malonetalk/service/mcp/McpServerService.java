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
package io.github.malonetalk.service.mcp;

import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.dto.McpServerRequest;
import io.github.malonetalk.model.po.McpServer;
import java.util.List;

/** MCP 配置业务契约；实现与事务边界位于 impl 包。 */
public interface McpServerService {

    /** 读取全部 MCP 服务器连接配置，供管理列表展示；不启动连接或注册工具。 */
    List<McpServer> findAll();

    /** 读取指定 MCP 服务器配置；记录不存在时抛出资源不存在异常。 */
    McpServer requireById(Integer id);

    /** 检查服务器名称唯一性后保存 MCP 连接配置，初始状态设为启用并返回保存的记录。 */
    McpServer create(McpServerRequest request);

    /** 更新指定服务器的连接参数并检查名称冲突，保留原启停状态，返回更新后的配置。 */
    McpServer update(Integer id, McpServerRequest request);

    /** 删除指定 MCP 配置；记录不存在或删除未生效时报告错误。 */
    void deleteById(Integer id);

    /** 将指定 MCP 配置切换为给定启停状态；仅更新配置，不连接或断开运行中的客户端。 */
    void updateStatus(Integer id, Status status);

    /** 按存储的状态编码筛选 MCP 配置，供启用或停用列表使用。 */
    List<McpServer> findByStatus(String status);
}
