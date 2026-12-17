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
package io.github.malonetalk.aop;

import io.github.malonetalk.agent.tools.RestTool;
import io.github.malonetalk.annotation.CliOperation;
import io.github.malonetalk.annotation.RequirePatScope;
import io.github.malonetalk.enums.PatScope;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.interceptor.AgentAuthInterceptor;
import io.github.malonetalk.model.bo.UserPatBo;
import io.github.malonetalk.utils.LogValueUtils;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 在带 PAT 的 HTTP 调用中按注解校验能力范围；JWT 与内置 Agent 调用保持原有权限链路。 */
@Aspect
@Component
@Order(-1)
@Slf4j
public class AgentPatScopeAspect {

    @Around(
            "@annotation(io.github.malonetalk.agent.tools.RestTool)"
                    + " || @annotation(io.github.malonetalk.annotation.CliOperation)"
                    + " || @annotation(io.github.malonetalk.annotation.RequirePatScope)"
                    + " || @within(io.github.malonetalk.annotation.RequirePatScope)")
    public Object checkScope(ProceedingJoinPoint invocation) throws Throwable {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            if (request.getAttribute(AgentAuthInterceptor.AUTHENTICATED_PAT_ATTRIBUTE)
                    instanceof UserPatBo pat) {
                PatScope required = requiredScope(invocation);
                if (required != null && !PatScope.has(pat.scope(), required)) {
                    MethodSignature signature = (MethodSignature) invocation.getSignature();
                    log.warn(
                            "Agent request rejected: PAT scope denied, operation={},"
                                    + " requiredScope={}",
                            LogValueUtils.identifier(
                                    signature.getDeclaringType().getSimpleName()
                                            + "."
                                            + signature.getName()),
                            required.name());
                    throw BusinessErrorBuilder.forType(ErrorType.FORBIDDEN)
                            .message(
                                    "The PAT does not have the required scope for this"
                                            + " operation.")
                            .hint(
                                    "Create a PAT with the required scope, or ask the user to"
                                            + " confirm.")
                            .toException();
                }
            }
        }
        return invocation.proceed();
    }

    private PatScope requiredScope(ProceedingJoinPoint invocation) {
        MethodSignature signature = (MethodSignature) invocation.getSignature();
        Class<?> targetClass = AopUtils.getTargetClass(invocation.getTarget());
        Method method = AopUtils.getMostSpecificMethod(signature.getMethod(), targetClass);
        RequirePatScope explicit = method.getAnnotation(RequirePatScope.class);
        if (explicit == null) {
            explicit = targetClass.getAnnotation(RequirePatScope.class);
        }
        if (explicit != null) {
            return explicit.value();
        }
        if (method.isAnnotationPresent(CliOperation.class)) {
            return PatScope.SEMANTIC_MAINTAIN;
        }
        if (method.isAnnotationPresent(RestTool.class)) {
            return PatScope.QUERY;
        }
        return null;
    }
}
