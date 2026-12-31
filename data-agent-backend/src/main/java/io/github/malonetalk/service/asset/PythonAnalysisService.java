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

import io.agentscope.core.message.Msg;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.ToolResultBo;
import java.util.List;
import java.util.Optional;

/** 对已授权的会话结果执行 Python 分析并保存可继续引用的派生快照。 */
public interface PythonAnalysisService {
    /**
     * 校验 Python 权限、指标澄清状态及来源快照权限后，在受限进程中执行 code。
     * outputFormat 指定时或结果无法完整展示时校验导出权限；成功返回结果引用、展示内容和可选下载链接。
     * 容量、超时、取消和执行失败均抛业务异常，进程及临时文件由执行作用域释放。
     */
    ToolResultBo analyze(
            String resultId,
            String code,
            Optional<String> outputFormat,
            List<Msg> messages,
            ToolCallContext context);
}
