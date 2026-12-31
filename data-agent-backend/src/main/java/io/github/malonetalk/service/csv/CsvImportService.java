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
package io.github.malonetalk.service.csv;

import io.github.malonetalk.model.bo.CsvImportBo;
import io.github.malonetalk.model.bo.CsvImportPageBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.dto.CsvImportConfirmDto;
import io.github.malonetalk.model.dto.CsvParseOptions;
import org.springframework.web.multipart.MultipartFile;

/** 面向用户的 CSV 任务入口；user 必须来自已认证入口，功能权限由入口检查，服务再校验任务归属或表授权。 */
public interface CsvImportService {

    /** 验证已启用的 CSV 托管数据源并保存上传文件，登记以 user 为创建人的 PREVIEWED 任务，返回字段及样例行；失败时补偿删除暂存文件。 */
    CsvImportBo preview(UserContextBo user, MultipartFile file, CsvParseOptions options)
            throws Exception;

    /** 校验 user 可访问任务且状态为 PREVIEWED 或 IMPORT_FAILED、文件尚未过期，按新 options 重新预览并有条件更新解析配置。 */
    CsvImportBo repreview(UserContextBo user, String id, CsvParseOptions options) throws Exception;

    /** 校验 user 的任务访问权、待确认状态及字段配置，原子登记以 user 为提交人的新 QUEUED 批次；重复或并发确认复用已提交结果。 */
    CsvImportBo confirm(UserContextBo user, String id, CsvImportConfirmDto request);

    /** 要求 user 为超级管理员、任务创建者或具有当前物理表授权后返回任务详情；不重新解析 CSV，也不返回预览行。 */
    CsvImportBo get(UserContextBo user, String id);

    /** 按创建时间倒序返回 user 自建或具有表授权的任务，超级管理员可见全部；页码至少为 1，每页数量限制在 1 至 100。 */
    CsvImportPageBo list(UserContextBo user, int page, int pageSize);

    /** 校验 user 可访问处于 DATA_READY 或 SYNC_FAILED 的任务，登记新的同步批次及提交人；保留已导入物理表和原创建者。 */
    void retrySync(UserContextBo user, String id);

    /** 校验 user 的任务访问权后，协调删除预留、事务外物理表及文件清理和元数据删除；清理失败记录 DELETE_FAILED，便于重试。 */
    void delete(UserContextBo user, String id) throws Exception;
}
