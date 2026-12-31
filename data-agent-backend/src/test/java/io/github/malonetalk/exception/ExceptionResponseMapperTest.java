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
package io.github.malonetalk.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.agentscope.core.model.exception.AuthenticationException;
import java.sql.SQLSyntaxErrorException;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;

class ExceptionResponseMapperTest {
    private final ExceptionResponseMapper mapper = new ExceptionResponseMapper();

    @Test
    void modelAuthenticationFailureIsNotAUserLoginFailureOrGenericInternalError() {
        var cause =
                new AuthenticationException("upstream rejected secret-key", "test-model", "openai");
        var response = mapper.resolve(new CompletionException(cause));

        assertEquals(ErrorCode.MODEL_AUTHENTICATION_FAILED, response.errorCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), response.code());
        assertEquals(ErrorType.MODEL_AUTHENTICATION_FAILED.getMessage(), response.message());
        assertFalse(response.message().contains("secret-key"));
    }

    @Test
    void applicationLoginFailuresKeepTheirExistingCode() {
        var response =
                mapper.resolve(BusinessErrorBuilder.forType(ErrorType.UNAUTHORIZED).toException());

        assertEquals(ErrorCode.UNAUTHORIZED, response.errorCode());
        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.code());
    }

    @Test
    void managementDatabaseSchemaDriftRequiresMigration() {
        var cause =
                new SQLSyntaxErrorException(
                        "Unknown column 'title' in 'field list'", "42S22", 1054);

        var response =
                mapper.resolve(
                        new BadSqlGrammarException(
                                "query user_session", "SELECT title FROM user_session", cause));

        assertEquals(ErrorCode.SCHEMA_UPGRADE_REQUIRED, response.errorCode());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), response.code());
        assertEquals(ErrorType.SCHEMA_UPGRADE_REQUIRED.getMessage(), response.message());
        assertEquals(ErrorType.SCHEMA_UPGRADE_REQUIRED.getHint(), response.hint());
    }

    @Test
    void nonSchemaBadSqlGrammarStillMapsToSqlSyntaxError() {
        var cause =
                new SQLSyntaxErrorException("You have an error in your SQL syntax", "42000", 1064);

        var response =
                mapper.resolve(new BadSqlGrammarException("query user_session", "SELEC 1", cause));

        assertEquals(ErrorCode.SQL_SYNTAX_UNSUPPORTED, response.errorCode());
        assertEquals(HttpStatus.BAD_REQUEST.value(), response.code());
    }

    @Test
    void sqlExecutorBusinessExceptionKeepsItsOriginalCodeEvenWithSchemaDriftCause() {
        var cause =
                new SQLSyntaxErrorException(
                        "Unknown column 'title' in 'field list'", "42S22", 1054);
        var wrapped =
                BusinessErrorBuilder.forType(ErrorType.SQL_SYNTAX_UNSUPPORTED)
                        .message("SQL execution failed: " + cause.getMessage())
                        .cause(cause)
                        .toException();

        var response = mapper.resolve(new RuntimeException("outer", wrapped));

        assertEquals(ErrorCode.SQL_SYNTAX_UNSUPPORTED, response.errorCode());
        assertEquals(HttpStatus.BAD_REQUEST.value(), response.code());
        assertFalse(response.message().contains(ErrorType.SCHEMA_UPGRADE_REQUIRED.getMessage()));
    }

    @Test
    void rawSqlSyntaxErrorDoesNotRequireMigration() {
        var cause =
                new SQLSyntaxErrorException(
                        "Unknown column 'title' in 'field list'", "42S22", 1054);

        var response = mapper.resolve(cause);

        assertEquals(ErrorCode.SQL_SYNTAX_UNSUPPORTED, response.errorCode());
        assertEquals(HttpStatus.BAD_REQUEST.value(), response.code());
    }
}
