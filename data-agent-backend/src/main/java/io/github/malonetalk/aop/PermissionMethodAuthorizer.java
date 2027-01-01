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
import io.github.malonetalk.model.bo.StepUpBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.permission.SecondFactorService;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.util.Optional;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.expression.ExpressionException;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 方法切面的授权入口；负责固定功能权限和二次验证策略校验，不检查资源归属或改写 SQL。 */
@Component
public class PermissionMethodAuthorizer {
    private final PermissionService permissions;
    private final UserContextHolder users;
    private final SecondFactorService secondFactors;
    private final SpelExpressionParser expressions = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterNames =
            new DefaultParameterNameDiscoverer();

    @Autowired
    public PermissionMethodAuthorizer(
            PermissionService permissions,
            UserContextHolder users,
            ObjectProvider<SecondFactorService> secondFactors) {
        this(permissions, users, secondFactors.getIfAvailable());
    }

    public PermissionMethodAuthorizer(
            PermissionService permissions,
            UserContextHolder users,
            SecondFactorService secondFactors) {
        this.permissions = permissions;
        this.users = users;
        this.secondFactors = secondFactors;
    }

    /** 仅兼容不涉及二次验证的授权测试；实际容器装配使用完整构造器。 */
    public PermissionMethodAuthorizer(PermissionService permissions, UserContextHolder users) {
        this(permissions, users, TEST_SECOND_FACTOR_SERVICE);
    }

    private static final SecondFactorService TEST_SECOND_FACTOR_SERVICE =
            new SecondFactorService() {
                @Override
                public void requireEnabled() {}

                @Override
                public io.github.malonetalk.model.bo.SecondFactorStatusBo status(Integer userId) {
                    throw new IllegalStateException(
                            "Second-factor status is unavailable in tests.");
                }

                @Override
                public void requireSatisfied(UserContextBo user, String rawStepUpToken) {
                    // 兼容旧测试辅助构造：测试上下文未装配 SecondFactorService 时不做策略判断。
                }

                @Override
                public void requireValidStepUp(Integer userId, String rawStepUpToken) {}

                @Override
                public String requireManagementProof(
                        Integer userId,
                        String password,
                        String rawStepUpToken,
                        boolean allowRecovery) {
                    return "password";
                }

                @Override
                public StepUpBo issueStepUp(Integer userId, String method) {
                    throw new IllegalStateException("Step-up is unavailable in tests.");
                }

                @Override
                public io.github.malonetalk.model.bo.SecondFactorStatusBo updatePreference(
                        Integer userId, boolean enabled, String password, String rawStepUpToken) {
                    throw new IllegalStateException("Preference update is unavailable in tests.");
                }

                @Override
                public boolean hasBoundFactor(Integer userId) {
                    return false;
                }
            };

    /**
     * 按实际实现方法的权限声明授权；方法声明必须显式存在，显式用户 ID 每次重新加载身份和权限。
     *
     * <p>敏感操作在权限校验后按角色/用户策略校验 step-up 证明；非 HTTP 入口需通过
     * {@link RequirePermission#stepUpToken()} 显式传入，不能依赖 ThreadLocal。
     */
    public void authorize(Method method, Class<?> targetClass, Object[] arguments) {
        Method specificMethod = AopUtils.getMostSpecificMethod(method, targetClass);
        RequirePermission required = permission(specificMethod, method);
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
        if (required.secondFactorSensitive()) {
            if (secondFactors == null) {
                throw new IllegalStateException(
                        "Second-factor service is required for sensitive declaration: "
                                + specificMethod);
            }
            String stepUpToken =
                    resolveStepUpToken(required.stepUpToken(), specificMethod, arguments);
            secondFactors.requireSatisfied(user, stepUpToken);
        }
    }

    private RequirePermission permission(Method specific, Method original) {
        return Optional.ofNullable(
                        AnnotatedElementUtils.findMergedAnnotation(
                                specific, RequirePermission.class))
                .or(
                        () ->
                                Optional.ofNullable(
                                        AnnotatedElementUtils.findMergedAnnotation(
                                                original, RequirePermission.class)))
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
        Object value = evaluate(expression, "userId", method, arguments);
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

    private String resolveStepUpToken(String expression, Method method, Object[] arguments) {
        if (StringUtils.hasText(expression)) {
            Object value = evaluate(expression, "stepUpToken", method, arguments);
            if (value instanceof Optional<?> optional) {
                value = optional.orElse(null);
            }
            if (value == null) {
                return null;
            }
            if (!(value instanceof String token)) {
                throw new IllegalStateException(
                        "Permission stepUpToken expression must return String: " + method);
            }
            return token;
        }
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return request.getHeader(SecondFactorService.STEP_UP_HEADER);
        }
        return null;
    }

    private Object evaluate(String expression, String field, Method method, Object[] arguments) {
        try {
            var context = new MethodBasedEvaluationContext(null, method, arguments, parameterNames);
            return expressions.parseExpression(expression).getValue(context);
        } catch (ExpressionException exception) {
            throw new IllegalStateException(
                    "Cannot evaluate permission " + field + " expression: " + method, exception);
        }
    }
}
