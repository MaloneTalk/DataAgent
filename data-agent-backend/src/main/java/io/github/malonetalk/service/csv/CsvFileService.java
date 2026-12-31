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

import io.github.malonetalk.model.bo.CsvPreviewBo;
import io.github.malonetalk.model.dto.CsvParseOptions;
import java.io.IOException;
import java.nio.file.Path;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.web.multipart.MultipartFile;

/** CSV 暂存文件与解析能力，不负责导入任务的状态编排。 */
public interface CsvFileService {

    /** 按任务 id 保存受体积限制的 CSV 原文件，返回 SHA-256 供确认导入时校验完整性；不创建导入任务记录。 */
    String save(String id, MultipartFile file) throws Exception;

    /** 重新读取原文件并校验哈希，防止预览后文件被修改再进入导入。 */
    void verify(String id, String expectedHash) throws Exception;

    /** 按受约束的任务标识解析暂存文件路径，不允许调用方传任意磁盘路径。 */
    Path path(String id);

    /** 删除指定任务的暂存文件；文件已经不存在时保持幂等。 */
    void delete(String id) throws IOException;

    /** 按指定编码和 CSV 解析选项打开文件；调用方负责关闭返回的解析器。 */
    CSVParser open(String id, CsvParseOptions options) throws IOException;

    /** 解析预览行并推断字段结构，校验文件格式但不创建数据库表。 */
    CsvPreviewBo preview(String id, CsvParseOptions options) throws IOException;

    /** 校验 record 的实际列数与预期 columns 一致且字段未超限制，返回该行字节量估计，供导入批次大小控制。 */
    long validateAndMeasure(CSVRecord record, int columns);
}
