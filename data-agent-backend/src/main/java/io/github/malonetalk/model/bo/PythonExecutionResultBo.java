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
package io.github.malonetalk.model.bo;

import io.github.malonetalk.exception.ErrorCode;
import java.nio.file.Path;
import java.util.Optional;

/** Python 进程的受限输出；导出路径只在对应执行作用域关闭前有效。 */
public record PythonExecutionResultBo(
        Optional<QueryResult> result,
        String output,
        Optional<Path> exportFile,
        Optional<ErrorCode> failureCode) {
    /** 保存成功结果和补充输出；导出文件仍由执行作用域管理，发布前不能关闭作用域。 */
    public static PythonExecutionResultBo success(
            QueryResult result, String output, Optional<Path> exportFile) {
        return new PythonExecutionResultBo(
                Optional.of(result), output, exportFile, Optional.empty());
    }

    /** 保留失败类型和诊断输出，调用方无需从输出文本推断超时、取消或执行错误。 */
    public static PythonExecutionResultBo failure(ErrorCode errorCode, String output) {
        return new PythonExecutionResultBo(
                Optional.empty(), output, Optional.empty(), Optional.of(errorCode));
    }
}
