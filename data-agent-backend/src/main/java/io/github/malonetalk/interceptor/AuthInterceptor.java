/*
 * Copyright (C) 2026 github.com/MaloneTalk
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
package io.github.malonetalk.interceptor;

import io.github.malonetalk.annotation.LoginRequired;
import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.holder.UserContextHolder;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.utils.BearerTokenUtils;
import io.github.malonetalk.utils.JwtUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

/**
 * HTTP 认证入口：校验 JWT 并建立当前用户，覆盖 /api/**，放行登录与错误页。
 *
 * <p>保留未声明访问策略默认拒绝的入口规则；{@link RequirePermission} 的功能权限
 * 由方法切面校验，用户上下文在请求结束或转入异步处理后清理。
 */
@Component
@AllArgsConstructor
public class AuthInterceptor implements AsyncHandlerInterceptor {

    private final PermissionService permissions;
    private final JwtUtils jwtUtil;
    private final UserContextHolder userContextHolder;

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        JwtUtils.TokenClaims claims = jwtUtil.parse(BearerTokenUtils.extract(request));
        if (claims == null) {
            throw BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException();
        }
        UserContextBo context = permissions.user(claims.userId(), claims.tokenVersion());
        userContextHolder.set(context);

        try {
            if (!(handler instanceof HandlerMethod method)) {
                throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN).toException();
            }
            RequirePermission required = method.getMethodAnnotation(RequirePermission.class);
            if (required == null)
                required = method.getBeanType().getAnnotation(RequirePermission.class);
            boolean declaresPermission = required != null && required.value().length > 0;
            if (!declaresPermission
                    && !method.hasMethodAnnotation(LoginRequired.class)
                    && !method.getBeanType().isAnnotationPresent(LoginRequired.class)) {
                throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                        .message("Endpoint has no access policy.")
                        .toException();
            }
            if (Boolean.TRUE.equals(context.mustChangePassword())
                    && !passwordChangeAllowed(request)) {
                throw BusinessErrorBuilder.forType(ErrorType.PASSWORD_CHANGE_REQUIRED)
                        .toException();
            }
            return true;
        } catch (RuntimeException ex) {
            userContextHolder.clear();
            throw ex;
        }
    }

    /** 强制改密期间仅允许查看当前账号和提交改密请求，其他业务接口统一拒绝。 */
    private boolean passwordChangeAllowed(HttpServletRequest request) {
        String path = request.getRequestURI();
        return ("GET".equals(request.getMethod()) && "/api/auth/me".equals(path))
                || ("POST".equals(request.getMethod()) && "/api/auth/change-password".equals(path));
    }

    @Override
    public void afterConcurrentHandlingStarted(
            HttpServletRequest request, HttpServletResponse response, Object handler) {
        userContextHolder.clear();
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception ex) {
        userContextHolder.clear();
    }
}
