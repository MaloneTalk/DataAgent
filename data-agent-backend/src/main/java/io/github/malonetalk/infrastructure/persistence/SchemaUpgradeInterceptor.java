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
package io.github.malonetalk.infrastructure.persistence;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import java.sql.SQLException;
import java.util.Set;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.stereotype.Component;

/**
 * 识别应用数据库结构落后导致的缺列或缺表错误，转换为可操作的迁移错误。
 *
 * <p>MyBatis 只访问应用元数据库；用户数据源 SQL 由 {@code SqlExecutor} 直接执行并自行分类。
 * 这里只匹配缺列/缺表，避免把普通 SQL 语法错误误报为需要执行迁移。
 */
@Component
@Intercepts({
    @Signature(
            type = Executor.class,
            method = "query",
            args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}),
    @Signature(
            type = Executor.class,
            method = "update",
            args = {MappedStatement.class, Object.class})
})
public class SchemaUpgradeInterceptor implements Interceptor {

    private static final Set<Integer> SCHEMA_DRIFT_ERROR_CODES = Set.of(1054, 1146);
    private static final Set<String> SCHEMA_DRIFT_SQL_STATES = Set.of("42S22", "42S02");

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        try {
            return invocation.proceed();
        } catch (Throwable exception) {
            if (isSchemaDrift(exception)) {
                throw BusinessErrorBuilder.forType(ErrorType.SCHEMA_UPGRADE_REQUIRED)
                        .cause(exception)
                        .toException();
            }
            throw exception;
        }
    }

    private boolean isSchemaDrift(Throwable exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (!(current instanceof SQLException sqlException)) continue;
            String state = sqlException.getSQLState();
            if (SCHEMA_DRIFT_ERROR_CODES.contains(sqlException.getErrorCode())
                    || (state != null && SCHEMA_DRIFT_SQL_STATES.contains(state))) {
                return true;
            }
        }
        return false;
    }
}
