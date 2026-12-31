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
package io.github.malonetalk.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 标记 Controller 方法可被语义层维护 CLI 动态发现和调用。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface CliOperation {

    /** 全局唯一的稳定操作名，例如 semantic.table.update。 */
    String name();

    /** 面向外部 Agent 的能力说明，描述用途、副作用和确认要求。 */
    String description();

    /** 调用前需要满足的业务约束；用于描述跨字段规则和领域限制。 */
    String[] constraints() default {};

    /** 是否只读；必须显式声明，false 表示有副作用，调用前需要用户确认。 */
    boolean readOnly();
}
