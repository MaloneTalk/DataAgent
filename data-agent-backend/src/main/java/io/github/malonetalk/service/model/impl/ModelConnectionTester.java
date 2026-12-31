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
package io.github.malonetalk.service.model.impl;

import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.exception.AuthenticationException;
import io.agentscope.core.model.exception.PermissionDeniedException;
import io.github.malonetalk.model.bo.ModelTestResultBo;
import io.github.malonetalk.spi.model.ModelConfigBo;
import io.github.malonetalk.spi.model.ModelFactory;
import io.github.malonetalk.utils.LogValueUtils;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 执行模型最小探活请求并归类错误；日志与返回文案均不包含 API Key。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ModelConnectionTester {
    private static final Duration TEST_TIMEOUT = Duration.ofSeconds(20);

    private final ModelFactory modelFactory;

    public ModelTestResultBo test(ModelConfigBo config) {
        long startedAt = System.nanoTime();
        try {
            var model = modelFactory.getInstance(config);
            Msg probe = Msg.builder().role(MsgRole.USER).textContent("ping").build();
            var response =
                    model.stream(
                                    List.of(probe),
                                    List.of(),
                                    GenerateOptions.builder().maxTokens(16).build())
                            .timeout(TEST_TIMEOUT)
                            .next()
                            .block(TEST_TIMEOUT.plusSeconds(5));
            long latencyMs = elapsedMillis(startedAt);
            if (response == null) {
                log.warn(
                        "operation=model.config.test outcome=failed provider={}"
                                + " cause=empty_response latencyMs={}",
                        LogValueUtils.identifier(config.provider()),
                        latencyMs);
                return new ModelTestResultBo(false, "模型未返回响应。", latencyMs);
            }
            log.info(
                    "operation=model.config.test outcome=success provider={} latencyMs={}",
                    LogValueUtils.identifier(config.provider()),
                    latencyMs);
            return new ModelTestResultBo(true, "连接成功", latencyMs);
        } catch (RuntimeException exception) {
            long latencyMs = elapsedMillis(startedAt);
            log.warn(
                    "operation=model.config.test outcome=failed provider={} error={} latencyMs={}",
                    LogValueUtils.identifier(config.provider()),
                    exception.getClass().getSimpleName(),
                    latencyMs);
            return new ModelTestResultBo(false, failureMessage(exception), latencyMs);
        }
    }

    private String failureMessage(Throwable exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof AuthenticationException
                    || current instanceof PermissionDeniedException) {
                return "模型鉴权失败，请检查 API Key 和接入地址。";
            }
            if (current instanceof TimeoutException
                    || current instanceof SocketTimeoutException
                    || current instanceof HttpTimeoutException) {
                return "模型连接超时，请检查接入地址和网络。";
            }
        }
        return "模型调用失败，请检查模型名称、接入地址和网络。";
    }

    private long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
