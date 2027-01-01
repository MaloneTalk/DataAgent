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

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.ErrorCode;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明调用方法前必须具备的功能权限，由权限切面执行。
 *
 * <p>仅支持方法级声明。如果用户不具备相应的权限则返回 403。
 * 与 {@link ErrorCode#FORBIDDEN} 联动。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /** 所需功能权限；业务入口必须至少声明一项。 */
    PermissionEnum[] value();

    /** 默认要求全部权限；共享查询入口可显式选择满足任意一项。 */
    boolean anyOf() default false;

    /**
     * 从方法参数解析用户 ID 的 SpEL 表达式，例如 {@code #context.userId()} 或 {@code #userId}。
     *
     * <p>表达式必须返回正整数 Integer，身份及权限按该 ID 重新加载；仅 Controller 可留空，
     * 使用 HTTP 认证入口建立的当前用户。Service 和异步入口必须显式指定，不能依赖 ThreadLocal。
     */
    String userId() default "";

    /** 该操作受二次验证策略保护；是否实际强制由角色和用户策略决定。 */
    boolean secondFactorSensitive() default false;

    /**
     * 从方法参数解析 step-up token 的 SpEL 表达式，例如 {@code #ctx.stepUpToken().orElse(null)}。
     *
     * <p>留空时仅从当前 HTTP 请求头读取；非 HTTP 入口必须显式指定，不能依赖 ThreadLocal。
     */
    String stepUpToken() default "";
}
