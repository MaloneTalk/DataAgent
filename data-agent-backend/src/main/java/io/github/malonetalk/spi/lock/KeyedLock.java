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
package io.github.malonetalk.spi.lock;

import java.util.function.Supplier;

/** 按业务 key 串行执行的互斥锁契约；调用方必须保证锁覆盖完整的事务提交过程。 */
public interface KeyedLock {

    /**
     * 在指定 key 的互斥保护下执行 action 并返回结果。
     *
     * <p>action 内的业务变更必须在 action 返回前完成事务提交；不得嵌套获取不同 key。
     */
    <T> T withLock(String key, Supplier<T> action);

    /** 在指定 key 的互斥保护下执行无返回值动作。 */
    default void withLock(String key, Runnable action) {
        withLock(
                key,
                () -> {
                    action.run();
                    return null;
                });
    }
}
