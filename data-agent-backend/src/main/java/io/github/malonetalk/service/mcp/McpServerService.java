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
package io.github.malonetalk.service.mcp;

import io.github.malonetalk.entity.McpServer;
import io.github.malonetalk.enums.Status;
import java.util.List;

/** MCP 配置业务契约；实现与事务边界位于 impl 包。 */
public interface McpServerService {

    /** 查询全部业务记录，保持业务定义的排序。 */
    List<McpServer> findAll();

    /** 读取指定 ID 的记录；不存在时抛出资源不存在异常。 */
    McpServer requireById(Integer id);

    /** 校验业务输入并创建MCP 配置记录。 */
    McpServer create(McpServer server);

    /** 校验业务约束并更新MCP 配置记录。 */
    McpServer update(Integer id, McpServer server);

    /** 校验业务约束后删除指定 ID 的记录。 */
    void deleteById(Integer id);

    /** 校验状态切换条件并更新启停状态。 */
    void updateStatus(Integer id, Status status);

    /** 按状态查询业务记录。 */
    List<McpServer> findByStatus(String status);
}
