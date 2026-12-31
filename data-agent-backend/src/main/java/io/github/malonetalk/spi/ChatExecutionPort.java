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
package io.github.malonetalk.spi;

import java.util.Optional;
import reactor.core.publisher.Mono;

/** 对话执行生命周期端口，隔离 Agent 编排与底层执行注册、取消及清理机制。 */
public interface ChatExecutionPort {
    /** 登记会话唯一的在途执行；未指定执行 ID 时生成新 ID，上一轮尚未退出时拒绝登记。 */
    Execution start(String sessionId, Optional<String> executionId);

    /** 取消指定会话的匹配执行并等待清理确认；执行不匹配或无法确认结束时报告失败。 */
    void cancel(String sessionId, String executionId);

    /** 单次对话的生命周期句柄，同时提供工具所需的取消检查与 JDBC 查询跟踪能力。 */
    interface Execution extends ExecutionHandle {
        /** 返回收到取消请求时完成的信号，供对话流停止上游执行。 */
        Mono<Void> cancellation();

        /** 发起当前执行及其关联查询的取消；最终清理确认由 finish 完成。 */
        void cancel();

        /** 结束当前执行并等待关联查询退出；清理完成后释放登记，无法确认退出时报告失败。 */
        Mono<Void> finish();
    }
}
