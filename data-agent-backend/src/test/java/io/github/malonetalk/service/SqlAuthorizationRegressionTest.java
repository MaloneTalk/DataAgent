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
package io.github.malonetalk.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.infrastructure.datasource.DynamicDataSourceManager;
import io.github.malonetalk.infrastructure.sql.SqlExecutor;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.CsvImportMapper;
import io.github.malonetalk.mapper.RoleCapabilityMapper;
import io.github.malonetalk.mapper.RoleHiddenColumnMapper;
import io.github.malonetalk.mapper.RoleRowPermissionMapper;
import io.github.malonetalk.mapper.RoleTablePermissionMapper;
import io.github.malonetalk.mapper.SysUserMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.converter.RowPermissionConverter;
import io.github.malonetalk.model.converter.UserConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.model.po.RoleHiddenColumnPo;
import io.github.malonetalk.model.po.RoleRowPermissionPo;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import io.github.malonetalk.model.po.SysUserPo;
import io.github.malonetalk.service.csv.impl.CsvAccessServiceImpl;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.permission.impl.DataPermissionServiceImpl;
import io.github.malonetalk.service.permission.impl.PermissionServiceImpl;
import io.github.malonetalk.service.semantic.impl.SemanticMetadataQueryServiceImpl;
import io.github.malonetalk.service.sql.SqlExecutionService;
import io.github.malonetalk.service.sql.SqlJoinValidationService;
import io.github.malonetalk.service.sql.impl.SqlExecutionServiceImpl;
import io.github.malonetalk.service.sql.impl.SqlPermissionServiceImpl;
import io.github.malonetalk.utils.JsonUtils;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.json.JsonMapper;

class SqlAuthorizationRegressionTest {
    private final DatasourcePo datasource = new DatasourcePo();
    private SqlExecutionService executor;

    @BeforeEach
    void setup() {
        var users = mock(SysUserMapper.class);
        var datasources = mock(DatasourceQueryService.class);
        when(datasources.findById(1)).thenReturn(Optional.of(datasource));
        var capabilities = mock(RoleCapabilityMapper.class);
        var tables = mock(RoleTablePermissionMapper.class);
        var rows = mock(RoleRowPermissionMapper.class);
        var columns = mock(RoleHiddenColumnMapper.class);
        var metadata = mock(ColumnSemanticInfoMapper.class);
        var storedUser = new SysUserPo();
        storedUser.setId(7);
        storedUser.setRoleId(2);
        storedUser.setSuperAdmin(false);
        storedUser.setStatus(1);
        when(users.selectAuthProjection(7)).thenReturn(storedUser);
        when(capabilities.selectCodes(2)).thenReturn(List.of("analysis:sql:execute"));
        var grant = new RoleTablePermissionPo();
        grant.setTableName("orders");
        when(tables.selectByRoleAndDatasource(2, 1)).thenReturn(List.of(grant));
        var row = new RoleRowPermissionPo();
        row.setTableName("orders");
        row.setScopeMode("ALL");
        row.setExpectedRows(1);
        when(rows.selectByRoleAndDatasource(2, 1)).thenReturn(List.of(row));
        var hidden = new RoleHiddenColumnPo();
        hidden.setTableName("orders");
        hidden.setColumnName("secret");
        when(columns.selectByRoleAndDatasource(2, 1)).thenReturn(List.of(hidden));
        var id = new ColumnInfo();
        id.setColumnName("id");
        when(metadata.selectByDatasourceIdAndTableName(1, "orders")).thenReturn(List.of(id));
        var permissions =
                new SqlPermissionServiceImpl(
                        new SemanticMetadataQueryServiceImpl(mock(TableInfoMapper.class), metadata),
                        new PermissionServiceImpl(
                                users, capabilities, Mappers.getMapper(UserConverter.class)),
                        new DataPermissionServiceImpl(
                                tables,
                                columns,
                                datasources,
                                new CsvAccessServiceImpl(mock(CsvImportMapper.class)),
                                rows),
                        new RowPermissionConverter(new JsonUtils(JsonMapper.builder().build())));
        executor =
                new SqlExecutionServiceImpl(
                        new SqlExecutor(mock(DynamicDataSourceManager.class)),
                        permissions,
                        mock(SqlJoinValidationService.class));
        datasource.setId(1);
        datasource.setType("sqlite");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    SELECT id FROM orders LIMIT (SELECT secret FROM forbidden) | FORBIDDEN
                    SELECT id FROM orders OFFSET (SELECT secret FROM forbidden) | FORBIDDEN
                    SELECT id FROM orders LIMIT 1 OFFSET (SELECT secret FROM forbidden) | FORBIDDEN
                    SELECT id FROM orders FETCH FIRST (SELECT secret FROM forbidden) ROWS ONLY | FORBIDDEN
                    SELECT id FROM orders UNION SELECT id FROM orders LIMIT (SELECT secret FROM forbidden) | FORBIDDEN
                    (SELECT id FROM orders) LIMIT (SELECT secret FROM forbidden) | FORBIDDEN
                    SELECT * FROM (SELECT id FROM orders LIMIT (SELECT secret FROM forbidden)) nested | FORBIDDEN
                    SELECT id FROM orders LIMIT (SELECT secret FROM orders) | FORBIDDEN
                    SELECT SUM(id) OVER w FROM orders WINDOW w AS (ORDER BY (SELECT secret FROM forbidden)) | SQL_SYNTAX_UNSUPPORTED
                    SELECT SUM(id) OVER (ORDER BY (SELECT secret FROM forbidden)) FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT SUM(id) FILTER (WHERE (SELECT secret FROM forbidden) > 0) OVER () FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT id FROM orders WINDOW w AS (ORDER BY (SELECT secret FROM forbidden)) | SQL_SYNTAX_UNSUPPORTED
                    """)
    void rejectsUninspectedSubqueriesAndWindowExpressions(String sql, ErrorCode expectedCode) {
        var exception =
                assertThrows(
                        BusinessException.class,
                        () -> executor.authorizeSelect(datasource, sql, 7));
        assertEquals(expectedCode, exception.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "SELECT id FROM orders LIMIT 2 OFFSET 1",
                "SELECT id FROM orders UNION SELECT id FROM orders LIMIT 2",
                "(SELECT id FROM orders) LIMIT 2",
                "SELECT id FROM orders FETCH FIRST 2 ROWS ONLY"
            })
    void preservesOrdinaryPagination(String sql) {
        assertTrue(
                executor.authorizeSelect(datasource, sql, 7)
                        .select()
                        .toString()
                        .contains("SELECT \"id\" FROM \"orders\""));
    }

    @Test
    void authorizesAllowedSubqueriesInsidePagination() {
        String sql =
                executor.authorizeSelect(
                                datasource,
                                "SELECT id FROM orders LIMIT (SELECT MAX(id) FROM orders)",
                                7)
                        .select()
                        .toString();
        assertTrue(
                sql.contains("LIMIT (SELECT MAX(id) FROM (SELECT \"id\" FROM \"orders\") orders)"));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '"',
            textBlock =
                    """
                    SELECT id FROM orders WHERE id = ANY (SELECT secret FROM forbidden) | FORBIDDEN
                    SELECT id FROM orders WHERE id = ALL (SELECT secret FROM orders) | FORBIDDEN
                    SELECT id FROM orders WHERE id = SOME (SELECT secret FROM forbidden) | FORBIDDEN
                    SELECT TRIM('x' FROM (SELECT secret FROM forbidden LIMIT 1)) FROM orders | FORBIDDEN
                    SELECT TRIM(BOTH 'x' FROM (SELECT secret FROM orders LIMIT 1)) FROM orders | FORBIDDEN
                    SELECT TRIM(LEADING 'x' FROM LOAD_FILE('/etc/passwd')) FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT TRIM(TRAILING 'x' FROM @shared) FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT NEXT VALUE FOR secret_sequence FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT ARRAY[1] FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT ? FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT DATE_ADD(id, INTERVAL (SELECT secret FROM forbidden) DAY) FROM orders | SQL_SYNTAX_UNSUPPORTED
                    SELECT CAST((SELECT secret FROM forbidden) AS CHAR) FROM orders | FORBIDDEN
                    SELECT EXTRACT(YEAR FROM (SELECT secret FROM forbidden)) FROM orders | FORBIDDEN
                    SELECT id FROM orders WHERE id = ANY (SELECT LOAD_FILE('/etc/passwd')) | SQL_SYNTAX_UNSUPPORTED
                    """)
    void rejectsOmittedChildrenAndUnsupportedExpressionTypes(String sql, ErrorCode expectedCode) {
        var exception =
                assertThrows(
                        BusinessException.class,
                        () -> executor.authorizeSelect(datasource, sql, 7));
        assertEquals(expectedCode, exception.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "SELECT id FROM orders WHERE id = ANY (SELECT id FROM orders)",
                "SELECT id FROM orders WHERE id = ALL (SELECT id FROM orders)",
                "SELECT id FROM orders WHERE id = SOME (SELECT id FROM orders)",
                "SELECT TRIM('x' FROM (SELECT id FROM orders LIMIT 1)) FROM orders",
                "SELECT TRIM(BOTH 'x' FROM id) FROM orders",
                "SELECT CASE WHEN id BETWEEN 1 AND 2 THEN ABS(-id) ELSE 0 END FROM orders",
                "SELECT GROUP_CONCAT(id ORDER BY id SEPARATOR ',') FROM orders",
                "SELECT COUNT(*), SUM(id + 1) FROM orders WHERE id IN (1, 2)",
                "SELECT CAST(id AS CHAR), EXTRACT(YEAR FROM id), DATE_ADD(id, INTERVAL 1 DAY) FROM"
                        + " orders",
                "SELECT id FROM orders WHERE id LIKE 'x' ESCAPE 'y'"
            })
    void supportedExpressionsKeepAuthorizationAndTheColumnSnapshot(String sql) {
        var authorized = executor.authorizeSelect(datasource, sql, 7);
        assertTrue(authorized.select().toString().contains("SELECT \"id\" FROM \"orders\""));
        assertEquals(Map.of("orders", Set.of("id")), authorized.authorizedColumns());
    }
}
