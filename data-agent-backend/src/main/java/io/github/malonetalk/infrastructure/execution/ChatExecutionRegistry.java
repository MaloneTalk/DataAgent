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
package io.github.malonetalk.infrastructure.execution;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.spi.ChatExecutionPort;
import io.github.malonetalk.spi.ExecutionHandle;
import io.github.malonetalk.spi.ExecutionHandle.QueryHandle;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;

/** Keeps cancellation attached to the actual JDBC work, including work outliving its SSE stream. */
@Component
@Slf4j
public class ChatExecutionRegistry implements ChatExecutionPort {
    private final ConcurrentHashMap<String, Execution> running = new ConcurrentHashMap<>();

    /** 登记会话唯一的在途执行；上一轮未完全退出时拒绝同会话并发执行。 */
    @Override
    public Execution start(String sessionId, Optional<String> executionId) {
        var execution =
                new Execution(
                        sessionId,
                        executionId
                                .filter(id -> !id.isBlank())
                                .orElseGet(() -> UUID.randomUUID().toString()));
        if (running.putIfAbsent(sessionId, execution) != null) {
            throw BusinessErrorBuilder.forType(ErrorType.DATA_CONFLICT)
                    .message("The session is still executing.")
                    .toException();
        }
        return execution;
    }

    /** 按执行 ID 取消并等待清理确认；超时保留登记，防止旧 SQL 尚未结束就启动新一轮。 */
    @Override
    public void cancel(String sessionId, String executionId) {
        var execution =
                Optional.ofNullable(running.get(sessionId))
                        .filter(value -> value.executionId.equals(executionId))
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(
                                                        ErrorType.SQL_TERMINATION_UNCONFIRMED)
                                                .toException());
        try {
            // Include upstream cancellation and synchronous resource cleanup in the API deadline.
            // A timed-out wait leaves cleanup running and the execution registered.
            Mono.fromRunnable(execution::cancel)
                    .subscribeOn(Schedulers.boundedElastic())
                    .then(Mono.fromFuture(execution.finished, true))
                    .toFuture()
                    .get(10, TimeUnit.SECONDS);
            log.info("Chat cancellation confirmed; database tasks exited: sessionId={}", sessionId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BusinessErrorBuilder.forType(ErrorType.SQL_TERMINATION_UNCONFIRMED)
                    .cause(e)
                    .toException();
        } catch (ExecutionException | TimeoutException e) {
            throw BusinessErrorBuilder.forType(ErrorType.SQL_TERMINATION_UNCONFIRMED)
                    .cause(e)
                    .toException();
        }
    }

    /** 将 JDBC 语句纳入执行取消链；没有聊天执行上下文时仍返回可关闭的独立查询句柄。 */
    public static QueryHandle track(
            Optional<? extends ExecutionHandle> execution, PreparedStatement statement) {
        return execution
                .map(value -> (QueryHandle) value.track(statement))
                .orElseGet(() -> new QueryTask(statement, Optional.empty()));
    }

    public final class Execution implements ChatExecutionPort.Execution, AutoCloseable {
        private final String sessionId;
        private final String executionId;
        private final Set<QueryTask> tasks = new HashSet<>();
        private final Sinks.Empty<Void> cancellation = Sinks.empty();
        private final CompletableFuture<Void> finished = new CompletableFuture<>();
        private volatile boolean cancelled;
        private boolean closed;
        private boolean unconfirmed;

        private Execution(String sessionId, String executionId) {
            this.sessionId = sessionId;
            this.executionId = executionId;
        }

        @Override
        public Mono<Void> cancellation() {
            return cancellation.asMono();
        }

        /** 对结果导出等无需 JDBC 的处理步骤检查取消，避免取消后继续生成或发布文件。 */
        @Override
        public synchronized void checkCancelled() {
            if (cancelled || closed || Thread.currentThread().isInterrupted())
                throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED).toException();
        }

        @Override
        public synchronized QueryTask track(PreparedStatement statement) {
            if (cancelled || closed)
                throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED).toException();
            var task = new QueryTask(statement, Optional.of(this));
            tasks.add(task);
            return task;
        }

        @Override
        public void cancel() {
            synchronized (this) {
                cancelled = true;
                tasks.forEach(QueryTask::cancel);
            }
            cancellation.tryEmitEmpty();
        }

        private synchronized void complete(QueryTask task) {
            unconfirmed |= task.unconfirmed;
            tasks.remove(task);
            completeIfFinished();
        }

        @Override
        public synchronized void close() {
            closed = true;
            if (!tasks.isEmpty()) {
                cancelled = true;
                tasks.forEach(QueryTask::cancel);
            }
            completeIfFinished();
        }

        @Override
        public Mono<Void> finish() {
            close();
            return Mono.fromFuture(finished, true)
                    .timeout(Duration.ofSeconds(10))
                    .onErrorMap(
                            error ->
                                    BusinessErrorBuilder.forType(
                                                    ErrorType.SQL_TERMINATION_UNCONFIRMED)
                                            .cause(error)
                                            .toException());
        }

        private void completeIfFinished() {
            if (!closed || !tasks.isEmpty()) return;
            if (unconfirmed)
                finished.completeExceptionally(
                        BusinessErrorBuilder.forType(ErrorType.SQL_TERMINATION_UNCONFIRMED)
                                .toException());
            else finished.complete(null);
            running.remove(sessionId, this);
        }
    }

    public static final class QueryTask implements QueryHandle {
        private final PreparedStatement statement;
        private final Optional<Execution> execution;
        private final CountDownLatch finished = new CountDownLatch(1);
        private CompletableFuture<Void> cancellation = CompletableFuture.completedFuture(null);
        private boolean cancellationStarted;
        private boolean unconfirmed;

        private QueryTask(PreparedStatement statement, Optional<Execution> execution) {
            this.statement = statement;
            this.execution = execution;
        }

        public boolean cancelled() {
            return execution.map(value -> value.cancelled).orElse(false)
                    || Thread.currentThread().isInterrupted();
        }

        public void checkCancelled() {
            if (cancelled())
                throw BusinessErrorBuilder.forType(ErrorType.REQUEST_CANCELLED).toException();
        }

        private synchronized void cancel() {
            if (cancellationStarted || finished.getCount() == 0) return;
            cancellationStarted = true;
            cancellation =
                    Mono.<Void>fromRunnable(
                                    () -> {
                                        long deadline =
                                                System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                                        try {
                                            // Repeat to cover cancellation racing with
                                            // executeQuery()
                                            // starting.
                                            do {
                                                try {
                                                    statement.cancel();
                                                } catch (SQLException e) {
                                                    log.debug("JDBC cancellation failed", e);
                                                }
                                            } while (!finished.await(100, TimeUnit.MILLISECONDS)
                                                    && System.nanoTime() < deadline);
                                        } catch (InterruptedException e) {
                                            Thread.currentThread().interrupt();
                                            throw new IllegalStateException(
                                                    "JDBC cancellation interrupted", e);
                                        }
                                    })
                            .subscribeOn(Schedulers.boundedElastic())
                            .toFuture();
        }

        public void awaitCancellation() {
            CompletableFuture<Void> pending;
            synchronized (this) {
                finished.countDown();
                pending = cancellation;
            }
            try {
                // The API wait is bounded; keep this connection until cancellation really exits.
                pending.join();
            } catch (CompletionException e) {
                unconfirmed = true;
                throw BusinessErrorBuilder.forType(ErrorType.SQL_TERMINATION_UNCONFIRMED)
                        .cause(e)
                        .toException();
            }
        }

        public void unconfirmed() {
            unconfirmed = true;
        }

        @Override
        public void close() {
            finished.countDown();
            execution.ifPresent(value -> value.complete(this));
        }
    }
}
