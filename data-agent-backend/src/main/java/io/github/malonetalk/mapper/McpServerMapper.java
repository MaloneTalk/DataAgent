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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.model.po.McpServer;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface McpServerMapper extends AuditableMapper<McpServer> {

    default List<McpServer> selectAll() {
        return selectList(Wrappers.<McpServer>lambdaQuery().orderByDesc(McpServer::getCreateTime));
    }

    default McpServer selectByName(String name) {
        return selectOne(Wrappers.<McpServer>lambdaQuery().eq(McpServer::getName, name));
    }

    default List<McpServer> selectByStatus(String status) {
        return selectList(
                Wrappers.<McpServer>lambdaQuery()
                        .eq(McpServer::getStatus, status)
                        .orderByDesc(McpServer::getCreateTime));
    }
}
