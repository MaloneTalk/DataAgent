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
package io.github.malonetalk.service.cli;

import io.github.malonetalk.model.bo.UserContextBo;
import java.io.OutputStream;
import java.util.Optional;

/** 外部 PAT/CLI 按 result_id 导出已有完整快照为 CSV。 */
public interface AgentResultExportService {
    /**
     * 建立外部会话上下文，校验指标澄清、导出权限、结果归属、来源数据权限和未截断状态，
     * 并按与内部导出相同的 CSV 规则写入 output
     */
    void exportCsv(
            UserContextBo user,
            Optional<String> externalSessionId,
            String resultId,
            OutputStream output);
}
