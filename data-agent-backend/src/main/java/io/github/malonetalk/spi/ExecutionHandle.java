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

import java.sql.PreparedStatement;

/** Cancellation boundary shared by tools and JDBC execution, independent of the chat registry. */
public interface ExecutionHandle {
    /** 检查当前执行是否取消；已取消时中止后续业务。 */
    void checkCancelled();

    /** 登记本次 JDBC 查询，返回负责取消确认和释放登记的句柄。 */
    QueryHandle track(PreparedStatement statement);

    /** JDBC 查询在执行、取消确认和资源释放期间共享的控制句柄。 */
    interface QueryHandle extends AutoCloseable {
        /** 返回当前查询是否已收到取消请求。 */
        boolean cancelled();

        /** 已取消时抛出取消异常，阻止继续读取查询结果。 */
        void checkCancelled();

        /** 等待底层取消完成，避免旧查询尚未结束时发起后续操作。 */
        void awaitCancellation();

        /** 标记底层查询终止尚未确认，保留后续取消探活约束。 */
        void unconfirmed();

        /** 释放当前查询的登记与关联资源。 */
        @Override
        void close();
    }
}
