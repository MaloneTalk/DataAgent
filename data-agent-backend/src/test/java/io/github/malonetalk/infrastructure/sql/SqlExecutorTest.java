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
package io.github.malonetalk.infrastructure.sql;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.exception.ExceptionResponseMapper;
import io.github.malonetalk.infrastructure.datasource.DynamicDataSourceManager;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.sql.SqlExecutionService;
import io.github.malonetalk.service.sql.SqlJoinValidationService;
import io.github.malonetalk.service.sql.SqlPermissionService;
import io.github.malonetalk.service.sql.impl.SqlExecutionServiceImpl;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLSyntaxErrorException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.Select;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SqlExecutorTest {

    private final SqlPermissionService permissions = mock(SqlPermissionService.class);
    private final SqlExecutor executor = new SqlExecutor(mock(DynamicDataSourceManager.class));
    private final SqlExecutionService executionService =
            new SqlExecutionServiceImpl(
                    executor, permissions, mock(SqlJoinValidationService.class));

    @Test
    void sharedSelectEntryPassesParsedSelectToDataAuthorization() {
        DatasourcePo datasource = new DatasourcePo();
        when(permissions.authorize(eq(7), same(datasource), any(Select.class), eq(Map.of())))
                .thenAnswer(invocation -> new AuthorizedSqlBo(invocation.getArgument(2), Map.of()));
        assertEquals(
                "SELECT id FROM orders",
                executionService
                        .authorizeSelect(datasource, "SELECT id FROM orders;", 7)
                        .select()
                        .toString());
        verify(permissions).authorize(eq(7), same(datasource), any(Select.class), eq(Map.of()));
    }

    @Test
    void sharedSelectEntryRejectsWritesBeforeAuthorization() {
        assertThrows(
                BusinessException.class,
                () ->
                        executionService.authorizeSelect(
                                new DatasourcePo(), "DELETE FROM orders", 7));
        verifyNoInteractions(permissions);
    }

    @Test
    void userDatasourceSqlErrorsStayBusinessErrorsWhenFinallyMapped() throws Exception {
        DatasourcePo datasource = new DatasourcePo();
        datasource.setId(7);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString(), anyInt(), anyInt())).thenReturn(statement);
        when(statement.executeQuery())
                .thenThrow(
                        new SQLSyntaxErrorException(
                                "Unknown column 'title' in 'field list'", "42S22", 1054));
        DynamicDataSourceManager manager = mock(DynamicDataSourceManager.class);
        when(manager.getOrCreateDataSource(datasource)).thenReturn(dataSource);
        when(manager.withDriverClassLoader(any(), any()))
                .thenAnswer(
                        invocation ->
                                ((java.util.function.Supplier<?>) invocation.getArgument(1)).get());
        SqlExecutor sqlExecutor = new SqlExecutor(manager);

        BusinessException error =
                assertThrows(
                        BusinessException.class,
                        () ->
                                sqlExecutor.execute(
                                        datasource,
                                        "SELECT title FROM user_session",
                                        List.of(),
                                        Optional.empty(),
                                        10,
                                        1024));

        assertEquals(ErrorCode.SQL_SYNTAX_UNSUPPORTED, error.getErrorCode());
        assertTrue(error.getMessage().startsWith("SQL execution failed:"));
        assertEquals(
                ErrorCode.SQL_SYNTAX_UNSUPPORTED,
                new ExceptionResponseMapper().resolve(error).errorCode());
    }

    @Test
    void acceptsBusinessTableCountsAndAppliesOuterRowLimit() throws Exception {
        String sql =
                """
                SELECT 'ticket' t, COUNT(*) c FROM ticket
                UNION ALL SELECT 'audit_log', COUNT(*) FROM audit_log
                UNION ALL SELECT 'status_event', COUNT(*) FROM status_event
                UNION ALL SELECT 'dispatch_record', COUNT(*) FROM dispatch_record
                UNION ALL SELECT 'acceptance_seq', COUNT(*) FROM acceptance_seq
                UNION ALL SELECT 'ticket_attachment', COUNT(*) FROM ticket_attachment
                UNION ALL SELECT 'idempotency', COUNT(*) FROM idempotency
                """
                        .trim();

        assertEquals(sql, executor.validateSelectSql(sql + ";"));
        assertEquals(
                "SELECT * FROM (" + CCJSqlParserUtil.parse(sql) + ") AS _sandbox LIMIT 201",
                executor.validateAndTransform(sql));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "SELECT acceptance_no FROM ticket",
                "SELECT operator_id FROM audit_log UNION SELECT operator_id FROM status_event",
                "(SELECT operator_id FROM audit_log) UNION ALL (SELECT operator_id FROM"
                        + " status_event)",
                "((SELECT acceptance_no FROM ticket))"
            })
    void acceptsPlainUnionAndParenthesedQueries(String sql) {
        assertEquals(sql, executor.validateSelectSql(sql));
    }

    @Test
    void preservesUnionOrderingAndExistingLimit() {
        String sql =
                "SELECT operator_id, created_at FROM audit_log "
                        + "UNION ALL SELECT operator_id, created_at FROM status_event "
                        + "ORDER BY created_at DESC LIMIT 20";

        assertEquals(sql, executor.validateAndTransform(sql));
    }

    @Test
    void branchLimitDoesNotReplaceOverallLimit() {
        String sql =
                "(SELECT operator_id FROM audit_log LIMIT 10) "
                        + "UNION ALL (SELECT operator_id FROM status_event LIMIT 10)";

        assertEquals(
                "SELECT * FROM (" + sql + ") AS _sandbox LIMIT 201",
                executor.validateAndTransform(sql));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "SELECT operator_id INTO copied_users FROM audit_log",
                "SELECT operator_id INTO copied_users FROM audit_log UNION ALL SELECT operator_id"
                        + " FROM status_event",
                "SELECT operator_id FROM audit_log UNION ALL SELECT operator_id INTO copied_users"
                        + " FROM status_event",
                "((SELECT operator_id INTO copied_users FROM audit_log))",
                "SELECT operator_id FROM audit_log UNION ALL ((SELECT operator_id INTO copied_users"
                        + " FROM status_event))"
            })
    void rejectsSelectIntoInEveryUnionBranchAndParenthesis(String sql) {
        BusinessException error =
                assertThrows(BusinessException.class, () -> executor.validateSelectSql(sql));

        assertEquals(ErrorCode.SQL_NOT_ALLOWED, error.getErrorCode());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    DELETE FROM ticket | SQL_NOT_ALLOWED
                    SELECT FROM | SQL_SYNTAX_UNSUPPORTED
                    VALUES (1), (2) | SQL_SYNTAX_UNSUPPORTED
                    """)
    void rejectsInvalidOrUnsupportedStatementsWithBusinessError(
            String sql, ErrorCode expectedCode) {
        BusinessException error =
                assertThrows(BusinessException.class, () -> executor.validateSelectSql(sql));

        assertEquals(expectedCode, error.getErrorCode());
    }

    @Test
    void truncateFallsBackOnBlankAndCapsLongMessages() {
        assertEquals("unknown database error", SqlExecutor.truncate(null));
        assertEquals("unknown database error", SqlExecutor.truncate("  "));
        assertEquals("duplicate key value", SqlExecutor.truncate("duplicate key value"));
        assertEquals(203, SqlExecutor.truncate("x".repeat(400)).length());
        assertEquals("x".repeat(200) + "...", SqlExecutor.truncate("x".repeat(400)));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void validatesDeeplyNestedAstWithoutOverflow(boolean selectInto) throws Exception {
        String sql =
                selectInto
                        ? "SELECT operator_id INTO copied_users FROM audit_log"
                        : "SELECT operator_id FROM audit_log";
        Select select = (Select) CCJSqlParserUtil.parse(sql);
        // Build the AST directly to isolate our traversal from the parser's nesting limits.
        for (int i = 0; i < 20_000; i++) {
            select = new ParenthesedSelect().withSelect(select);
        }
        Select root = select;
        if (selectInto) {
            BusinessException error =
                    assertThrows(
                            BusinessException.class,
                            () -> SelectSqlPolicy.validateSelectBody(root));
            assertEquals(ErrorCode.SQL_NOT_ALLOWED, error.getErrorCode());
        } else {
            assertDoesNotThrow(() -> SelectSqlPolicy.validateSelectBody(root));
        }
    }
}
