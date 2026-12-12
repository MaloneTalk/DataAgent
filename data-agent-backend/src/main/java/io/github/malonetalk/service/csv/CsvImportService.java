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
package io.github.malonetalk.service.csv;

import io.github.malonetalk.model.bo.CsvImportBo;
import io.github.malonetalk.model.bo.CsvImportPageBo;
import io.github.malonetalk.model.dto.CsvImportConfirmDto;
import io.github.malonetalk.model.dto.CsvParseOptions;
import org.springframework.web.multipart.MultipartFile;

/** 面向用户的 CSV 上传、确认、查询、重试和删除业务入口。 */
public interface CsvImportService {

    /** 保存并预览新上传文件，登记待确认任务；失败时补偿删除暂存文件。 */
    CsvImportBo preview(MultipartFile file, CsvParseOptions options) throws Exception;

    /** 在任务仍可预览时重新解析原文件，并以状态条件更新解析选项与字段。 */
    CsvImportBo repreview(String id, CsvParseOptions options) throws Exception;

    /** 校验字段后原子登记新导入批次；重复或并发确认返回已提交任务，不重复建批次。 */
    CsvImportBo confirm(String id, CsvImportConfirmDto request);

    /** 读取当前用户有权查看的导入任务详情，不重新解析文件内容。 */
    CsvImportBo get(String id);

    /** 按创建者和当前表授权范围分页列出可见的导入任务。 */
    CsvImportPageBo list(int page, int pageSize);

    /** 为可重试任务登记新的同步批次，保留已导入的物理数据和原始创建者。 */
    void retrySync(String id);

    /** 协调删除预留、事务外文件及物理表清理和最终元数据删除；失败保留可恢复状态。 */
    void delete(String id) throws Exception;
}
