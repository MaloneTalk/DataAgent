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

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 在 Controller、业务和工具方法进入事务前统一校验固定功能权限。 */
@Aspect
@Component
@Order(0)
@RequiredArgsConstructor
public class MethodPermissionAspect {
    private final PermissionMethodAuthorizer authorizer;

    /** 拦截方法或类上的权限声明；错误协议由各调用入口处理。 */
    @Before(
            "@annotation(io.github.malonetalk.annotation.RequirePermission)"
                    + " || @within(io.github.malonetalk.annotation.RequirePermission)")
    public void authorize(JoinPoint invocation) {
        var signature = (MethodSignature) invocation.getSignature();
        authorizer.authorize(
                signature.getMethod(),
                AopUtils.getTargetClass(invocation.getTarget()),
                invocation.getArgs());
    }
}
