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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.model.po.TableExport;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TableExportMapper extends AuditableMapper<TableExport> {

    IPage<TableExport> selectPage(
            IPage<TableExport> page,
            @Param("sessionId") String sessionId,
            @Param("userId") Integer userId);

    /** csvContent 默认不参与查询；只有下载路径显式加载 BLOB，避免列表和详情读取大字段。 */
    default TableExport selectDownloadById(String id) {
        return selectOne(
                Wrappers.<TableExport>query()
                        .select(
                                "id",
                                "title",
                                "row_count",
                                "session_id",
                                "csv_content",
                                "create_time")
                        .eq("id", id));
    }
}
