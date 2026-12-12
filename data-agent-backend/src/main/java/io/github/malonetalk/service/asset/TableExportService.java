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

    /** 授权 SELECT 后执行有界导出并保存 CSV，沿用调用上下文的取消信号。 */
    TableExportResultBo create(TableExportCommandBo command);

    /** 按明确的访问范围分页查询导出记录。 */
    PageResponse<TableExportResponse> getExportPage(TableExportPageQuery query, AccessScope scope);

    /** 在指定访问范围内读取导出文件内容及下载名称。 */
    TableExportResource findDownload(String id, AccessScope scope);

    /** 校验业务约束后删除指定 ID 的记录。 */
    void deleteById(String id, AccessScope scope);
}
