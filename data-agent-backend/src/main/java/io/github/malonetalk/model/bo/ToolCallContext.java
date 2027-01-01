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

import io.github.malonetalk.spi.ExecutionHandle;
import java.util.List;
import java.util.Optional;
import lombok.Builder;

/**
 * 一次工具调用共享的执行上下文，避免会话、用户和数据源范围在多层传参时错配。
 * execution 在聊天流中承载取消信号；无聊天执行生命周期的 REST 工具调用使用 empty。
 */
@Builder
public record ToolCallContext(
        String sessionId,
        Integer userId,
        List<Integer> datasourceIds,
        Optional<ExecutionHandle> execution,
        Optional<String> stepUpToken,
        boolean suspendOnSecondFactor) {

    public ToolCallContext {
        datasourceIds = datasourceIds == null ? List.of() : List.copyOf(datasourceIds);
        execution = execution == null ? Optional.empty() : execution;
        stepUpToken = stepUpToken == null ? Optional.empty() : stepUpToken;
    }
}
