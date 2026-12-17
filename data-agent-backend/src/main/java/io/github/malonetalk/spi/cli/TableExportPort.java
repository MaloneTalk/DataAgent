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
package io.github.malonetalk.spi.cli;

import io.github.malonetalk.model.bo.ToolCallContext;
import java.io.OutputStream;

/** 外部 CLI 快照导出端口，隔离基础设施适配与表格导出服务实现。 */
public interface TableExportPort {
    /** 校验会话归属和来源权限后，将完整快照 CSV 写入 output，返回导出行数。 */
    int streamCsv(ToolCallContext context, String resultId, OutputStream output);
}
