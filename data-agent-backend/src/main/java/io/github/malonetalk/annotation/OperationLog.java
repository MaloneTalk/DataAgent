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

/**
 * 记录关键同步操作的完成摘要；仅用于以异常表达失败的公共实现方法。
 *
 * <p>异步流、任务投递及通过返回值表达失败的操作由实际完成出口记录。异常仍由最终处理出口记录，
 * 本注解不捕获异常、不打印完整参数或返回对象；事务操作在提交后记录完成。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {
    /** 稳定的业务操作名称，例如 pat.create。 */
    String value();

    /** 操作人 ID 的 SpEL 表达式；只取显式参数，不读取 HTTP ThreadLocal。 */
    String userId() default "";

    /** 会话 ID 的 SpEL 表达式；可通过 #result 引用同步返回值。 */
    String sessionId() default "";

    /** 任务 ID 的 SpEL 表达式；未涉及后台任务时留空。 */
    String taskId() default "";

    /** 目标资源 ID 的 SpEL 表达式；仅选择标识字段，禁止选择令牌、SQL 或数据内容。 */
    String resourceId() default "";

    /** 角色分配操作中的角色 ID 表达式，与目标用户或其他资源 ID 分开记录。 */
    String roleId() default "";
}
