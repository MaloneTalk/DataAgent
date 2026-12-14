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
package io.github.malonetalk.service.sql;

import io.github.malonetalk.model.bo.PreparedSqlQueryBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import java.io.OutputStream;

/** 将已授权的只读查询流式输出为 NDJSON 分帧数据，不保存服务端完整结果文件。 */
public interface SqlExportService {
    /**
     * 流式执行已授权查询并向 output 写入 NDJSON：首帧 meta（列名）、若干 rows 帧（每帧不超过配置批次）、
     * 末帧 end（总行数）。总字节数和总行数超过配置上限时失败，不截断结果。
     */
    void stream(PreparedSqlQueryBo query, ToolCallContext context, OutputStream output);
}
