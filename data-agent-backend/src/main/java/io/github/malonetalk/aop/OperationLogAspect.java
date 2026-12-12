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

import io.github.malonetalk.annotation.OperationLog;
import io.github.malonetalk.utils.LogValueUtils;
import java.lang.reflect.Method;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.reactivestreams.Publisher;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.ExpressionException;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 只记录同步业务完成摘要；位于权限校验之后、事务拦截器之外，异常交由最终出口记录一次。 */
@Aspect
@Component
@Order(1)
@Slf4j
public class OperationLogAspect {
    private final SpelExpressionParser expressions = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterNames =
            new DefaultParameterNameDiscoverer();

    /** 执行被标注的同步操作，完成后解析白名单标识并记录耗时；失败保持原异常传播。 */
    @Around(value = "@annotation(operation)", argNames = "invocation,operation")
    public Object record(ProceedingJoinPoint invocation, OperationLog operation) throws Throwable {
        long started = System.nanoTime();
        Object result = invocation.proceed();
        if (result instanceof Publisher<?>
                || result instanceof CompletionStage<?>
                || result instanceof Future<?>) {
            log.warn(
                    "Operation log skipped: operation={}, reason=asynchronous_result",
                    LogValueUtils.identifier(operation.value()));
            return result;
        }
        var signature = (MethodSignature) invocation.getSignature();
        Method method =
                AopUtils.getMostSpecificMethod(
                        signature.getMethod(), AopUtils.getTargetClass(invocation.getTarget()));
        var context =
                new MethodBasedEvaluationContext(
                        null, method, invocation.getArgs(), parameterNames);
        context.setVariable("result", result);
        String userId = identifier(operation.userId(), context, method);
        String sessionId = identifier(operation.sessionId(), context, method);
        String taskId = identifier(operation.taskId(), context, method);
        String resourceId = identifier(operation.resourceId(), context, method);
        String roleId = identifier(operation.roleId(), context, method);
        Runnable completed =
                () ->
                        log.info(
                                "Operation completed: operation={}, outcome=completed, userId={},"
                                        + " sessionId={}, taskId={}, resourceId={}, roleId={},"
                                        + " durationMs={}",
                                LogValueUtils.identifier(operation.value()),
                                userId,
                                sessionId,
                                taskId,
                                resourceId,
                                roleId,
                                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        afterCommit(completed);
        return result;
    }

    /** 外层事务仍在进行时延迟成功日志，避免参与事务的方法返回后又整体回滚。 */
    private void afterCommit(Runnable completed) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            completed.run();
                        }
                    });
        } else {
            completed.run();
        }
    }

    /** 只解析声明的标识字段；日志配置错误降级为缺失标识，不改变已完成的业务结果。 */
    private String identifier(
            String expression, MethodBasedEvaluationContext context, Method method) {
        if (expression.isBlank()) return "-";
        try {
            return LogValueUtils.identifier(
                    expressions.parseExpression(expression).getValue(context));
        } catch (ExpressionException | IllegalArgumentException exception) {
            log.warn("Operation log identifier unavailable: method={}", method.getName());
            return "-";
        }
    }
}
