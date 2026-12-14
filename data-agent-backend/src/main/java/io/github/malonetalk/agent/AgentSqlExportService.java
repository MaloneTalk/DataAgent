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
package io.github.malonetalk.agent;

import io.github.malonetalk.model.bo.SqlExportPreparationBo;
import io.github.malonetalk.model.bo.UserContextBo;
import java.io.OutputStream;
import java.util.Optional;

/** 外部 REST/CLI 流式 SQL 导出的准备与输出编排。 */
public interface AgentSqlExportService {
    /**
     * 建立外部会话上下文，并按与预览工具相同的指标澄清、数据源范围、只读 SQL、表列和 JOIN 规则完成授权。
     * 返回可传给 {@link #stream} 的准备结果；此时尚未向输出流写入任何数据。
     */
    SqlExportPreparationBo prepare(
            UserContextBo user,
            Optional<String> externalSessionId,
            Integer datasourceId,
            String sql);

    /** 将已授权查询流式写成 NDJSON 分帧数据到 output，不保存服务端完整结果文件。 */
    void stream(SqlExportPreparationBo prepared, OutputStream output);
}
