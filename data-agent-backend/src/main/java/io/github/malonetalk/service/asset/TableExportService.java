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
package io.github.malonetalk.service.asset;

import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.PageResponse;
import io.github.malonetalk.model.bo.TableExportCommandBo;
import io.github.malonetalk.model.bo.TableExportResource;
import io.github.malonetalk.model.bo.TableExportResponse;
import io.github.malonetalk.model.bo.TableExportResultBo;
import io.github.malonetalk.model.dto.TableExportPageQuery;

/** 表格导出业务契约；实现与事务边界位于 impl 包。 */
public interface TableExportService {

    /** 将已授权的完整结果保存为同 resultId 的 CSV 附件，不重新查询、不写导出数据库。 */
    TableExportResultBo create(TableExportCommandBo command);

    /** 按访问范围分页列出有效结果附件；legacy=true 时只读查询历史数据库导出。 */
    PageResponse<TableExportResponse> getExportPage(TableExportPageQuery query, AccessScope scope);

    /** 仅兼容读取历史数据库导出的内容及下载名称；新附件通过结果下载接口读取。 */
    TableExportResource findDownload(String id, AccessScope scope);

    /** 删除所选格式的附件，不删除数据行、快照元信息或其他格式文件。 */
    void deleteAttachment(String resultId, String format, AccessScope scope);
}
