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
package io.github.malonetalk.service.asset;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.TableExportCommandBo;
import io.github.malonetalk.model.bo.TableExportResource;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.dto.TableExportPageQuery;
import java.io.OutputStream;

/** 表格导出业务契约；实现与事务边界位于 impl 包。 */
public interface TableExportService {

    /**
     * 将 command 中已授权的完整快照导出为同 resultId 的 CSV 附件，返回下载展示信息。
     * 由快照服务检查会话与结果归属；本服务检查未截断状态和配置行数上限，不重新查询数据库或新增历史导出记录。
     */
    TableExportResponse create(TableExportCommandBo command);

    /**
     * 按当前工具上下文解析 resultId 对应的外部快照，校验会话归属、来源权限、未截断和导出行数上限，
     * 并按与内部导出相同的 CSV 规则直接写入 output；不创建服务端附件或下载链接，返回导出行数。
     */
    int streamCsv(ToolCallContext context, String resultId, OutputStream output);

    /**
     * 在 scope 范围内按可选会话筛选已发布附件，按创建时间倒序返回分页展示信息。
     * query.legacy 为 true 时改为只读查询历史数据库导出；指定会话时先检查该会话的访问权限。
     */
    IPage<TableExportResponse> getExportPage(TableExportPageQuery query, AccessScope scope);

    /**
     * 在指定 sessionId 内按历史导出 ID 读取轻量记录，校验会话一致性及 scope 后再加载 CSV 内容和下载名称。
     * 历史数据库导出缺少可重验的来源，只允许超级管理员全量范围下载。当前快照附件由 ResultSnapshotService 定位并下载。
     */
    TableExportResource findDownload(String sessionId, String id, AccessScope scope);

    /**
     * 委托快照生命周期服务检查 scope 和会话归属，删除指定 sessionId 内 resultId 对应的格式附件及展示描述。
     * 删除附件后原查询结果仍可继续分析，数据行、快照元信息和其他格式附件保留。
     */
    void deleteAttachment(String sessionId, String resultId, String format, AccessScope scope);
}
