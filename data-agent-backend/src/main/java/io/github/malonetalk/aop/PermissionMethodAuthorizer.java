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
package io.github.malonetalk.aop;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.permission.PermissionService;
import java.lang.reflect.Method;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.expression.ExpressionException;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.util.StringUtils;

/** 方法切面的授权入口；仅负责固定功能权限，不检查资源归属或改写 SQL。 */
@Component
@RequiredArgsConstructor
public class PermissionMethodAuthorizer {
    private final PermissionService permissions;
    private final UserContextHolder users;
    private final SpelExpressionParser expressions = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterNames =
            new DefaultParameterNameDiscoverer();

    /**
     * 按实际实现方法的权限声明授权；方法声明覆盖类声明，显式用户 ID 每次重新加载身份和权限。
     *
     * <p>调用方仅对带权限声明的方法调用本入口；缺少声明或非 HTTP 方法未提供身份表达式视为配置错误。
     * 权限异常交由 HTTP、SSE 或工具调用入口转换为各自的错误协议。
     */
    public void authorize(Method method, Class<?> targetClass, Object[] arguments) {
        Method specificMethod = AopUtils.getMostSpecificMethod(method, targetClass);
        RequirePermission required = permission(specificMethod, method, targetClass);
        if (required.value().length == 0) {
            throw new IllegalStateException("Permission declaration is empty: " + specificMethod);
        }
        UserContextBo user =
                StringUtils.hasText(required.userId())
                        ? permissions.user(
                                resolveUserId(required.userId(), specificMethod, arguments))
                        : httpUser(targetClass, specificMethod);
        if (required.anyOf()) {
            permissions.requireAny(user, required.value());
        } else {
            permissions.require(user, required.value());
        }
    }

    private RequirePermission permission(Method specific, Method original, Class<?> targetClass) {
        return Optional.ofNullable(
                        AnnotatedElementUtils.findMergedAnnotation(
                                specific, RequirePermission.class))
                .or(
                        () ->
                                Optional.ofNullable(
                                        AnnotatedElementUtils.findMergedAnnotation(
                                                original, RequirePermission.class)))
                .or(
                        () ->
                                Optional.ofNullable(
                                        AnnotatedElementUtils.findMergedAnnotation(
                                                targetClass, RequirePermission.class)))
                .orElseThrow(
                        () ->
                                new IllegalStateException(
                                        "Missing permission declaration: " + specific));
    }

    private UserContextBo httpUser(Class<?> targetClass, Method method) {
        if (!AnnotatedElementUtils.hasAnnotation(targetClass, Controller.class)) {
            throw new IllegalStateException(
                    "Non-HTTP permission declaration requires a userId expression: " + method);
        }
        return Optional.ofNullable(users.get())
                .orElseThrow(
                        () -> BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException());
    }

    private Integer resolveUserId(String expression, Method method, Object[] arguments) {
        Object value;
        try {
            var context = new MethodBasedEvaluationContext(null, method, arguments, parameterNames);
            value = expressions.parseExpression(expression).getValue(context);
        } catch (ExpressionException exception) {
            throw new IllegalStateException(
                    "Cannot evaluate permission userId expression: " + method, exception);
        }
        if (value == null) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        if (!(value instanceof Integer userId)) {
            throw new IllegalStateException(
                    "Permission userId expression must return Integer: " + method);
        }
        if (userId <= 0) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        return userId;
    }
}
