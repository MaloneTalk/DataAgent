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

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 组合数字状态、业务标识、失败原因与恢复建议的错误模板；不同场景可以共用同一个业务码。 */
@Getter
@RequiredArgsConstructor
public enum ErrorType {
    BAD_REQUEST(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.BAD_REQUEST,
            ErrorMessages.INVALID_REQUEST_PARAMETERS,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    UNAUTHORIZED(
            ErrorStatusCodes.UNAUTHORIZED,
            ErrorCode.UNAUTHORIZED,
            ErrorMessages.UNAUTHORIZED,
            ErrorHints.PROVIDE_VALID_CREDENTIALS),

    VALIDATION_FAILED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.VALIDATION_FAILED,
            ErrorMessages.INVALID_REQUEST_PARAMETERS,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    SQL_NOT_ALLOWED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SQL_NOT_ALLOWED,
            ErrorMessages.SQL_NOT_ALLOWED,
            ErrorHints.USE_AUTHORIZED_SQL),

    RESOURCE_NOT_FOUND(
            ErrorStatusCodes.NOT_FOUND,
            ErrorCode.RESOURCE_NOT_FOUND,
            ErrorMessages.RESOURCE_NOT_FOUND,
            ErrorHints.REFRESH_AVAILABLE_RESOURCES),

    FORBIDDEN(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.FORBIDDEN,
            ErrorMessages.FORBIDDEN,
            ErrorHints.REQUEST_AUTHORIZED_ACCESS),

    REQUEST_CANCELLED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.REQUEST_CANCELLED,
            ErrorMessages.REQUEST_CANCELLED,
            ErrorHints.WAIT_FOR_NEW_INSTRUCTION),

    REQUEST_TIMEOUT(
            ErrorStatusCodes.GATEWAY_TIMEOUT,
            ErrorCode.REQUEST_TIMEOUT,
            ErrorMessages.REQUEST_TIMEOUT,
            ErrorHints.VERIFY_COMPLETION_BEFORE_RETRY),

    QUERY_TIMEOUT(
            ErrorStatusCodes.GATEWAY_TIMEOUT,
            ErrorCode.QUERY_TIMEOUT,
            ErrorMessages.QUERY_TIMEOUT,
            ErrorHints.REDUCE_QUERY_WORKLOAD),

    PYTHON_EXECUTION_FAILED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.PYTHON_EXECUTION_FAILED,
            ErrorMessages.PYTHON_EXECUTION_FAILED,
            ErrorHints.CORRECT_PYTHON_RESULT),

    PYTHON_CAPACITY_EXCEEDED(
            ErrorStatusCodes.TOO_MANY_REQUESTS,
            ErrorCode.PYTHON_CAPACITY_EXCEEDED,
            ErrorMessages.PYTHON_CAPACITY_EXCEEDED,
            ErrorHints.WAIT_FOR_PYTHON_CAPACITY),

    SQL_SYNTAX_UNSUPPORTED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SQL_SYNTAX_UNSUPPORTED,
            ErrorMessages.SQL_SYNTAX_UNSUPPORTED,
            ErrorHints.SIMPLIFY_SQL_DIALECT),

    SCHEMA_UPGRADE_REQUIRED(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.SCHEMA_UPGRADE_REQUIRED,
            ErrorMessages.SCHEMA_UPGRADE_REQUIRED,
            ErrorHints.SCHEMA_UPGRADE_REQUIRED),

    CLIENT_VERSION_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.CLIENT_VERSION_INVALID,
            ErrorMessages.CLIENT_VERSION_INVALID,
            ErrorHints.CLIENT_VERSION_INVALID),

    CLIENT_VERSION_UNSUPPORTED(
            ErrorStatusCodes.UPGRADE_REQUIRED,
            ErrorCode.CLIENT_VERSION_UNSUPPORTED,
            ErrorMessages.CLIENT_VERSION_UNSUPPORTED,
            ErrorHints.CLIENT_VERSION_UNSUPPORTED),

    SQL_TERMINATION_UNCONFIRMED(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.SQL_TERMINATION_UNCONFIRMED,
            ErrorMessages.SQL_TERMINATION_UNCONFIRMED,
            ErrorHints.CONFIRM_DATABASE_TERMINATION),

    MODEL_EXECUTION_FAILED(
            ErrorStatusCodes.BAD_GATEWAY,
            ErrorCode.MODEL_EXECUTION_FAILED,
            ErrorMessages.MODEL_EXECUTION_FAILED,
            ErrorHints.CHECK_MODEL_SERVICE),

    TABLE_HIDDEN(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.TABLE_HIDDEN,
            ErrorMessages.TABLE_HIDDEN,
            ErrorHints.REQUEST_AUTHORIZED_ACCESS),

    TABLE_NOT_SYNCHRONIZED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.TABLE_NOT_SYNCHRONIZED,
            ErrorMessages.TABLE_NOT_SYNCHRONIZED,
            ErrorHints.TABLE_NOT_SYNCHRONIZED),

    COLUMN_NOT_SYNCHRONIZED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.COLUMN_NOT_SYNCHRONIZED,
            ErrorMessages.COLUMN_NOT_SYNCHRONIZED,
            ErrorHints.COLUMN_NOT_SYNCHRONIZED),

    NO_ACTIVE_DATASOURCE(
            ErrorStatusCodes.NOT_FOUND,
            ErrorCode.NO_ACTIVE_DATASOURCE,
            ErrorMessages.NO_ACTIVE_DATASOURCE,
            ErrorHints.SELECT_AVAILABLE_DATASOURCE),

    UNSUPPORTED_DATASOURCE_TYPE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.UNSUPPORTED_DATASOURCE_TYPE,
            ErrorMessages.UNSUPPORTED_DATASOURCE_TYPE,
            ErrorHints.USE_SUPPORTED_DATASOURCE),

    DATASOURCE_CONNECTION_FAILED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.DATASOURCE_CONNECTION_FAILED,
            ErrorMessages.DATASOURCE_CONNECTION_FAILED,
            ErrorHints.DATASOURCE_CONNECTION_FAILED),

    DATASOURCE_PASSWORD_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.DATASOURCE_PASSWORD_INVALID,
            ErrorMessages.DATASOURCE_PASSWORD_INVALID,
            ErrorHints.DATASOURCE_PASSWORD_INVALID),

    DATASOURCE_URL_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.DATASOURCE_URL_INVALID,
            ErrorMessages.DATASOURCE_URL_INVALID,
            ErrorHints.DATASOURCE_URL_INVALID),

    MODEL_API_KEY_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.MODEL_API_KEY_INVALID,
            ErrorMessages.MODEL_API_KEY_INVALID,
            ErrorHints.MODEL_API_KEY_INVALID),

    JDBC_DRIVER_NOT_FOUND(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.JDBC_DRIVER_NOT_FOUND,
            ErrorMessages.JDBC_DRIVER_NOT_FOUND,
            ErrorHints.INSTALL_JDBC_DRIVER),

    JDBC_DRIVER_COORDINATES_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.JDBC_DRIVER_COORDINATES_INVALID,
            ErrorMessages.JDBC_DRIVER_COORDINATES_INVALID,
            ErrorHints.CHECK_JDBC_DRIVER_COORDINATES),

    JDBC_DRIVER_ARTIFACT_NOT_FOUND(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.JDBC_DRIVER_ARTIFACT_NOT_FOUND,
            ErrorMessages.JDBC_DRIVER_ARTIFACT_NOT_FOUND,
            ErrorHints.CHECK_JDBC_DRIVER_ARTIFACT_NOT_FOUND),

    JDBC_DRIVER_RESOLVE_FAILED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.JDBC_DRIVER_RESOLVE_FAILED,
            ErrorMessages.JDBC_DRIVER_RESOLVE_FAILED,
            ErrorHints.CHECK_JDBC_DRIVER_REPOSITORY),

    JDBC_DRIVER_INSTALL_INTERRUPTED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.JDBC_DRIVER_INSTALL_INTERRUPTED,
            ErrorMessages.JDBC_DRIVER_INSTALL_INTERRUPTED,
            ErrorHints.RETRY_JDBC_DRIVER_INSTALL),

    JDBC_DRIVER_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.JDBC_DRIVER_INVALID,
            ErrorMessages.JDBC_DRIVER_INVALID,
            ErrorHints.CHECK_JDBC_DRIVER_ARTIFACT),

    JDBC_DRIVER_CLASS_REQUIRED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.JDBC_DRIVER_CLASS_REQUIRED,
            ErrorMessages.JDBC_DRIVER_CLASS_REQUIRED,
            ErrorHints.SELECT_JDBC_DRIVER_CLASS),

    JDBC_DRIVER_IN_USE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.JDBC_DRIVER_IN_USE,
            ErrorMessages.JDBC_DRIVER_IN_USE,
            ErrorHints.REMOVE_JDBC_DRIVER_REFERENCES),

    JDBC_DRIVER_LOAD_FAILED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.JDBC_DRIVER_LOAD_FAILED,
            ErrorMessages.JDBC_DRIVER_LOAD_FAILED,
            ErrorHints.CHECK_JDBC_DRIVER_RUNTIME),

    JDBC_DRIVER_STORAGE_FAILED(
            ErrorStatusCodes.INTERNAL_SERVER_ERROR,
            ErrorCode.JDBC_DRIVER_STORAGE_FAILED,
            ErrorMessages.JDBC_DRIVER_STORAGE_FAILED,
            ErrorHints.CHECK_JDBC_DRIVER_RUNTIME),

    JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED,
            ErrorMessages.JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED,
            ErrorHints.ENABLE_JDBC_DRIVER_RUNTIME_EXTENSION),

    INVALID_RELATION_TYPE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.INVALID_RELATION_TYPE,
            ErrorMessages.INVALID_RELATION_TYPE,
            ErrorHints.USE_SUPPORTED_RELATION_TYPE),

    DATA_CONFLICT(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.DATA_CONFLICT,
            ErrorMessages.DATA_CONFLICT,
            ErrorHints.REFRESH_OPERATION_STATE),

    METRIC_SOURCE_MISSING(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.METRIC_SOURCE_MISSING,
            ErrorMessages.METRIC_SOURCE_MISSING,
            ErrorHints.METRIC_SOURCE_MISSING),

    METRIC_KEY_DUPLICATE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.METRIC_KEY_DUPLICATE,
            ErrorMessages.METRIC_KEY_DUPLICATE,
            ErrorHints.METRIC_KEY_DUPLICATE),

    METRIC_RESOLUTION_STALE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.METRIC_RESOLUTION_STALE,
            ErrorMessages.METRIC_RESOLUTION_STALE,
            ErrorHints.METRIC_RESOLUTION_STALE),

    METRIC_DEFINITION_REFERENCED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.METRIC_DEFINITION_REFERENCED,
            ErrorMessages.METRIC_DEFINITION_REFERENCED,
            ErrorHints.METRIC_DEFINITION_REFERENCED),

    METRIC_SEARCH_LIMIT_EXCEEDED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.METRIC_SEARCH_LIMIT_EXCEEDED,
            ErrorMessages.METRIC_SEARCH_LIMIT_EXCEEDED,
            ErrorHints.METRIC_SEARCH_LIMIT_EXCEEDED),

    METRIC_CANDIDATE_LIMIT_EXCEEDED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.METRIC_CANDIDATE_LIMIT_EXCEEDED,
            ErrorMessages.METRIC_CANDIDATE_LIMIT_EXCEEDED,
            ErrorHints.METRIC_CANDIDATE_LIMIT_EXCEEDED),

    METRIC_DEPENDENCY_LIMIT_EXCEEDED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.METRIC_DEPENDENCY_LIMIT_EXCEEDED,
            ErrorMessages.METRIC_DEPENDENCY_LIMIT_EXCEEDED,
            ErrorHints.METRIC_DEPENDENCY_LIMIT_EXCEEDED),

    MCP_SERVER_NAME_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.MCP_SERVER_NAME_ALREADY_EXISTS,
            ErrorMessages.MCP_SERVER_NAME_ALREADY_EXISTS,
            ErrorHints.CHOOSE_ANOTHER_NAME),

    MODEL_CONFIG_NAME_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.MODEL_CONFIG_NAME_ALREADY_EXISTS,
            ErrorMessages.MODEL_CONFIG_NAME_ALREADY_EXISTS,
            ErrorHints.CHOOSE_ANOTHER_NAME),

    MODEL_ENDPOINT_NAME_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.MODEL_ENDPOINT_NAME_ALREADY_EXISTS,
            ErrorMessages.MODEL_ENDPOINT_NAME_ALREADY_EXISTS,
            ErrorHints.CHOOSE_ANOTHER_NAME),

    MODEL_ENDPOINT_REFERENCED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.MODEL_ENDPOINT_REFERENCED,
            ErrorMessages.MODEL_ENDPOINT_REFERENCED,
            ErrorHints.MODEL_ENDPOINT_REFERENCED),

    USER_PAT_LIMIT_EXCEEDED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.USER_PAT_LIMIT_EXCEEDED,
            ErrorMessages.USER_PAT_LIMIT_EXCEEDED,
            ErrorHints.USER_PAT_LIMIT_EXCEEDED),

    ROLE_NAME_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.ROLE_NAME_ALREADY_EXISTS,
            ErrorMessages.ROLE_NAME_ALREADY_EXISTS,
            ErrorHints.CHOOSE_ANOTHER_NAME),

    ROLE_REFERENCED_BY_USERS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.ROLE_REFERENCED_BY_USERS,
            ErrorMessages.ROLE_REFERENCED_BY_USERS,
            ErrorHints.ROLE_REFERENCED_BY_USERS),

    SQL_SUBQUERY_ALIAS_REQUIRED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SQL_SUBQUERY_ALIAS_REQUIRED,
            ErrorMessages.SQL_SUBQUERY_ALIAS_REQUIRED,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    SQL_FEEDBACK_INVALID_VOTE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SQL_FEEDBACK_INVALID_VOTE,
            ErrorMessages.SQL_FEEDBACK_INVALID_VOTE,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    SQL_FEEDBACK_UNAVAILABLE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.SQL_FEEDBACK_UNAVAILABLE,
            ErrorMessages.SQL_FEEDBACK_UNAVAILABLE,
            ErrorHints.REFRESH_AVAILABLE_RESOURCES),

    LEGACY_EXPORT_DOWNLOAD_FORBIDDEN(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.LEGACY_EXPORT_DOWNLOAD_FORBIDDEN,
            ErrorMessages.LEGACY_EXPORT_DOWNLOAD_FORBIDDEN,
            ErrorHints.RECREATE_RESULT_SNAPSHOT),

    ROW_POLICY_COLUMN_UNAVAILABLE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROW_POLICY_COLUMN_UNAVAILABLE,
            ErrorMessages.ROW_POLICY_COLUMN_UNAVAILABLE,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROW_POLICY_TYPE_UNSUPPORTED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROW_POLICY_TYPE_UNSUPPORTED,
            ErrorMessages.ROW_POLICY_TYPE_UNSUPPORTED,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROW_POLICY_VALUE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROW_POLICY_VALUE_INVALID,
            ErrorMessages.ROW_POLICY_VALUE_INVALID,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROW_POLICY_INTEGER_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROW_POLICY_INTEGER_INVALID,
            ErrorMessages.ROW_POLICY_INTEGER_INVALID,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROW_POLICY_LIMIT_EXCEEDED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROW_POLICY_LIMIT_EXCEEDED,
            ErrorMessages.ROW_POLICY_LIMIT_EXCEEDED,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROW_POLICY_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROW_POLICY_INVALID,
            ErrorMessages.ROW_POLICY_INVALID,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROW_POLICY_UNAVAILABLE(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.ROW_POLICY_UNAVAILABLE,
            ErrorMessages.ROW_POLICY_UNAVAILABLE,
            ErrorHints.REQUEST_AUTHORIZED_ACCESS),

    ROW_IDENTITY_UNAVAILABLE(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.ROW_IDENTITY_UNAVAILABLE,
            ErrorMessages.ROW_IDENTITY_UNAVAILABLE,
            ErrorHints.REQUEST_AUTHORIZED_ACCESS),

    ROW_SCOPE_CHANGED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.ROW_SCOPE_CHANGED,
            ErrorMessages.ROW_SCOPE_CHANGED,
            ErrorHints.RECREATE_RESULT_SNAPSHOT),

    ROLE_DATA_SCOPE_INCOMPLETE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROLE_DATA_SCOPE_INCOMPLETE,
            ErrorMessages.ROLE_DATA_SCOPE_INCOMPLETE,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE,
            ErrorMessages.ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE,
            ErrorHints.CORRECT_REQUEST_PARAMETERS),

    ROLE_DATA_SCOPE_CHANGED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.ROLE_DATA_SCOPE_CHANGED,
            ErrorMessages.ROLE_DATA_SCOPE_CHANGED,
            ErrorHints.REFRESH_AVAILABLE_RESOURCES),

    ROLE_HAS_ACTIVE_INVITE_CODES(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.ROLE_HAS_ACTIVE_INVITE_CODES,
            ErrorMessages.ROLE_HAS_ACTIVE_INVITE_CODES,
            ErrorHints.ROLE_HAS_ACTIVE_INVITE_CODES),

    RELATION_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.RELATION_ALREADY_EXISTS,
            ErrorMessages.RELATION_ALREADY_EXISTS,
            ErrorHints.RELATION_ALREADY_EXISTS),

    RELATION_METADATA_INVALID(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.RELATION_METADATA_INVALID,
            ErrorMessages.RELATION_METADATA_INVALID,
            ErrorHints.RELATION_METADATA_INVALID),

    DOMAIN_NAME_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.DOMAIN_NAME_ALREADY_EXISTS,
            ErrorMessages.DOMAIN_NAME_ALREADY_EXISTS,
            ErrorHints.CHOOSE_ANOTHER_NAME),

    DOMAIN_DEFAULT_PROTECTED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.DOMAIN_DEFAULT_PROTECTED,
            ErrorMessages.DOMAIN_DEFAULT_PROTECTED,
            ErrorHints.DOMAIN_DEFAULT_PROTECTED),

    DOMAIN_IN_USE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.DOMAIN_IN_USE,
            ErrorMessages.DOMAIN_IN_USE,
            ErrorHints.DOMAIN_IN_USE),

    USERNAME_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.USERNAME_ALREADY_EXISTS,
            ErrorMessages.USERNAME_ALREADY_EXISTS,
            ErrorHints.USERNAME_ALREADY_EXISTS),

    INVALID_OLD_PASSWORD(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.INVALID_OLD_PASSWORD,
            ErrorMessages.INVALID_OLD_PASSWORD,
            ErrorHints.INVALID_OLD_PASSWORD),

    PASSWORD_RESET_UNSUPPORTED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.PASSWORD_RESET_UNSUPPORTED,
            ErrorMessages.PASSWORD_RESET_UNSUPPORTED,
            ErrorHints.PASSWORD_RESET_UNSUPPORTED),

    INVITE_CODE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.INVITE_CODE_INVALID,
            ErrorMessages.INVITE_CODE_INVALID,
            ErrorHints.INVITE_CODE_INVALID),

    INVITE_CODE_USAGE_CONFLICT(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.INVITE_CODE_USAGE_CONFLICT,
            ErrorMessages.INVITE_CODE_USAGE_CONFLICT,
            ErrorHints.INVITE_CODE_USAGE_CONFLICT),

    METRIC_CLARIFICATION_REQUIRED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.METRIC_CLARIFICATION_REQUIRED,
            ErrorMessages.METRIC_CLARIFICATION_REQUIRED,
            ErrorHints.CONFIRM_METRIC_SELECTION),

    BOUND_DATASOURCE_UNAVAILABLE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.BOUND_DATASOURCE_UNAVAILABLE,
            ErrorMessages.BOUND_DATASOURCE_UNAVAILABLE,
            ErrorHints.SELECT_AVAILABLE_DATASOURCE),

    BOUND_MODEL_UNAVAILABLE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.BOUND_MODEL_UNAVAILABLE,
            ErrorMessages.BOUND_MODEL_UNAVAILABLE,
            ErrorHints.BOUND_MODEL_UNAVAILABLE),

    METHOD_NOT_ALLOWED(
            ErrorStatusCodes.METHOD_NOT_ALLOWED,
            ErrorCode.METHOD_NOT_ALLOWED,
            ErrorMessages.METHOD_NOT_ALLOWED,
            ErrorHints.USE_SUPPORTED_HTTP_METHOD),

    UNSUPPORTED_MEDIA_TYPE(
            ErrorStatusCodes.UNSUPPORTED_MEDIA_TYPE,
            ErrorCode.UNSUPPORTED_MEDIA_TYPE,
            ErrorMessages.UNSUPPORTED_MEDIA_TYPE,
            ErrorHints.USE_SUPPORTED_CONTENT_TYPE),

    NOT_ACCEPTABLE(
            ErrorStatusCodes.NOT_ACCEPTABLE,
            ErrorCode.NOT_ACCEPTABLE,
            ErrorMessages.NOT_ACCEPTABLE,
            ErrorHints.USE_SUPPORTED_ACCEPT_TYPE),

    PAYLOAD_TOO_LARGE(
            ErrorStatusCodes.PAYLOAD_TOO_LARGE,
            ErrorCode.PAYLOAD_TOO_LARGE,
            ErrorMessages.PAYLOAD_TOO_LARGE,
            ErrorHints.REDUCE_PAYLOAD_SIZE),

    CSV_NOT_CONFIGURED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.CSV_NOT_CONFIGURED,
            ErrorMessages.CSV_NOT_CONFIGURED,
            ErrorHints.CONFIGURE_CSV_DATASOURCE),

    CSV_DATASOURCE_DISABLED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.CSV_DATASOURCE_DISABLED,
            ErrorMessages.CSV_DATASOURCE_DISABLED,
            ErrorHints.ENABLE_CSV_DATASOURCE),

    CSV_DATASOURCE_MANAGED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.CSV_DATASOURCE_MANAGED,
            ErrorMessages.CSV_DATASOURCE_MANAGED,
            ErrorHints.CSV_DATASOURCE_MANAGED),

    CSV_FILE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.CSV_FILE_INVALID,
            ErrorMessages.CSV_FILE_INVALID,
            ErrorHints.CORRECT_CSV_FILE),

    CSV_SCHEMA_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.CSV_SCHEMA_INVALID,
            ErrorMessages.CSV_SCHEMA_INVALID,
            ErrorHints.CORRECT_CSV_COLUMN_TYPES),

    CSV_TASK_NOT_FOUND(
            ErrorStatusCodes.NOT_FOUND,
            ErrorCode.CSV_TASK_NOT_FOUND,
            ErrorMessages.CSV_TASK_NOT_FOUND,
            ErrorHints.REFRESH_AVAILABLE_RESOURCES),

    CSV_TASK_STATE_CONFLICT(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.CSV_TASK_STATE_CONFLICT,
            ErrorMessages.CSV_TASK_STATE_CONFLICT,
            ErrorHints.REFRESH_OPERATION_STATE),

    CSV_TASK_OPERATION_NOT_ALLOWED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.CSV_TASK_OPERATION_NOT_ALLOWED,
            ErrorMessages.CSV_TASK_OPERATION_NOT_ALLOWED,
            ErrorHints.CSV_TASK_OPERATION_NOT_ALLOWED),

    CSV_TASK_DATASOURCE_MISMATCH(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.CSV_TASK_DATASOURCE_MISMATCH,
            ErrorMessages.CSV_TASK_DATASOURCE_MISMATCH,
            ErrorHints.CSV_TASK_DATASOURCE_MISMATCH),

    CSV_TABLE_NOT_READY(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.CSV_TABLE_NOT_READY,
            ErrorMessages.CSV_TABLE_NOT_READY,
            ErrorHints.WAIT_FOR_CSV_PUBLICATION),

    CSV_TABLE_DATASOURCE_MISMATCH(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.CSV_TABLE_DATASOURCE_MISMATCH,
            ErrorMessages.CSV_TABLE_DATASOURCE_MISMATCH,
            ErrorHints.CSV_TABLE_DATASOURCE_MISMATCH),

    CSV_TABLE_REFERENCED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.CSV_TABLE_REFERENCED,
            ErrorMessages.CSV_TABLE_REFERENCED,
            ErrorHints.REMOVE_CSV_REFERENCES),

    CSV_DELETE_FAILED(
            ErrorStatusCodes.INTERNAL_SERVER_ERROR,
            ErrorCode.CSV_DELETE_FAILED,
            ErrorMessages.CSV_DELETE_FAILED,
            ErrorHints.INSPECT_CSV_CLEANUP),

    SCHEMA_READ_FAILED(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.SCHEMA_READ_FAILED,
            ErrorMessages.SCHEMA_READ_FAILED,
            ErrorHints.RESTORE_SCHEMA_ACCESS),

    MODEL_PROVIDER_UNAVAILABLE(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.MODEL_PROVIDER_UNAVAILABLE,
            ErrorMessages.MODEL_PROVIDER_UNAVAILABLE,
            ErrorHints.CHECK_MODEL_CONFIGURATION),

    UNSUPPORTED_MODEL_PROVIDER(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.UNSUPPORTED_MODEL_PROVIDER,
            ErrorMessages.UNSUPPORTED_MODEL_PROVIDER,
            ErrorHints.UNSUPPORTED_MODEL_PROVIDER),

    MODEL_ENDPOINT_DISABLED(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.MODEL_ENDPOINT_DISABLED,
            ErrorMessages.MODEL_ENDPOINT_DISABLED,
            ErrorHints.MODEL_ENDPOINT_DISABLED),

    MODEL_AUTHENTICATION_FAILED(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.MODEL_AUTHENTICATION_FAILED,
            ErrorMessages.MODEL_AUTHENTICATION_FAILED,
            ErrorHints.CHECK_MODEL_CONFIGURATION),

    MODEL_NOT_CONFIGURED(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.MODEL_NOT_CONFIGURED,
            ErrorMessages.MODEL_NOT_CONFIGURED,
            ErrorHints.CHECK_MODEL_CONFIGURATION),

    DATA_SERVICE_UNAVAILABLE(
            ErrorStatusCodes.SERVICE_UNAVAILABLE,
            ErrorCode.DATA_SERVICE_UNAVAILABLE,
            ErrorMessages.DATA_SERVICE_UNAVAILABLE,
            ErrorHints.WAIT_FOR_DATA_SERVICE),

    OPERATION_FAILED(
            ErrorStatusCodes.INTERNAL_SERVER_ERROR,
            ErrorCode.OPERATION_FAILED,
            ErrorMessages.OPERATION_FAILED,
            ErrorHints.INSPECT_OPERATION_STATE),

    SQL_EXECUTION_FAILED(
            ErrorStatusCodes.INTERNAL_SERVER_ERROR,
            ErrorCode.SQL_EXECUTION_FAILED,
            ErrorMessages.SQL_EXECUTION_FAILED,
            ErrorHints.INSPECT_SQL_EXECUTION),

    DATA_ACCESS_FAILED(
            ErrorStatusCodes.INTERNAL_SERVER_ERROR,
            ErrorCode.DATA_ACCESS_FAILED,
            ErrorMessages.DATA_ACCESS_FAILED,
            ErrorHints.INSPECT_OPERATION_STATE),

    INTERNAL_ERROR(
            ErrorStatusCodes.INTERNAL_SERVER_ERROR,
            ErrorCode.INTERNAL_ERROR,
            ErrorMessages.INTERNAL_ERROR,
            ErrorHints.INSPECT_OPERATION_STATE),

    /** 结果快照文件缺失或历史引用失效。 */
    RESULT_UNAVAILABLE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.RESULT_UNAVAILABLE,
            ErrorMessages.RESULT_UNAVAILABLE,
            ErrorHints.RECREATE_RESULT_SNAPSHOT),

    /** 结果快照超过配置的行数或文件大小限制。 */
    RESULT_LIMIT_EXCEEDED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.RESULT_LIMIT_EXCEEDED,
            ErrorMessages.RESULT_LIMIT_EXCEEDED,
            ErrorHints.REDUCE_RESULT_SNAPSHOT),

    /** Python 超时场景，建议先减少输入或计算量。 */
    PYTHON_TIMEOUT(
            ErrorStatusCodes.GATEWAY_TIMEOUT,
            ErrorCode.PYTHON_TIMEOUT,
            ErrorMessages.PYTHON_TIMEOUT,
            ErrorHints.PYTHON_TIMEOUT),

    /** Python 取消场景，只有用户要求恢复时才重新执行。 */
    PYTHON_CANCELLED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.PYTHON_CANCELLED,
            ErrorMessages.PYTHON_CANCELLED,
            ErrorHints.PYTHON_CANCELLED),

    /** Python 结果超限场景，需先减少结果行列。 */
    PYTHON_RESULT_LIMIT(
            ErrorStatusCodes.PAYLOAD_TOO_LARGE,
            ErrorCode.PYTHON_RESULT_LIMIT,
            ErrorMessages.PYTHON_RESULT_LIMIT,
            ErrorHints.PYTHON_RESULT_LIMIT),

    /** Python 分析失败场景，依据诊断修正代码、输入和 result 格式。 */
    PYTHON_ANALYSIS_FAILED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.PYTHON_ANALYSIS_FAILED,
            ErrorMessages.PYTHON_ANALYSIS_FAILED,
            ErrorHints.PYTHON_ANALYSIS_FAILED),

    /** Python 并发许可用尽场景，等待正在执行的任务完成。 */
    PYTHON_BUSY(
            ErrorStatusCodes.TOO_MANY_REQUESTS,
            ErrorCode.PYTHON_BUSY,
            ErrorMessages.PYTHON_BUSY,
            ErrorHints.PYTHON_BUSY),

    /** 工具未注册；message 的 %s 为请求的工具名。 */
    TOOL_NOT_FOUND(
            ErrorStatusCodes.NOT_FOUND,
            ErrorCode.TOOL_NOT_FOUND,
            ErrorMessages.TOOL_NOT_FOUND,
            ErrorHints.TOOL_NOT_FOUND),

    /** 缺少工具必填参数；message 与 hint 的 %s 均为字段名。 */
    TOOL_PARAMETER_MISSING(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.TOOL_PARAMETER_MISSING,
            ErrorMessages.TOOL_PARAMETER_MISSING,
            ErrorHints.TOOL_PARAMETER_MISSING),

    /** 工具参数类型不匹配；message 与 hint 的 %s 均为字段名。 */
    TOOL_PARAMETER_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.TOOL_PARAMETER_INVALID,
            ErrorMessages.TOOL_PARAMETER_INVALID,
            ErrorHints.TOOL_PARAMETER_INVALID),

    /** 登录失败过多，暂时限制登录。 */
    LOGIN_RATE_LIMITED(
            ErrorStatusCodes.TOO_MANY_REQUESTS,
            ErrorCode.LOGIN_RATE_LIMITED,
            ErrorMessages.LOGIN_RATE_LIMITED,
            ErrorHints.LOGIN_RATE_LIMITED),

    /** 登录用户名或密码不正确。 */
    INVALID_CREDENTIALS(
            ErrorStatusCodes.UNAUTHORIZED,
            ErrorCode.INVALID_CREDENTIALS,
            ErrorMessages.INVALID_CREDENTIALS,
            ErrorHints.INVALID_CREDENTIALS),

    /** 登录账号已被禁用。 */
    ACCOUNT_DISABLED(
            ErrorStatusCodes.UNAUTHORIZED,
            ErrorCode.ACCOUNT_DISABLED,
            ErrorMessages.ACCOUNT_DISABLED,
            ErrorHints.ACCOUNT_DISABLED),

    /** 账号必须先完成密码修改。 */
    PASSWORD_CHANGE_REQUIRED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.PASSWORD_CHANGE_REQUIRED,
            ErrorMessages.PASSWORD_CHANGE_REQUIRED,
            ErrorHints.PASSWORD_CHANGE_REQUIRED),

    /** 账号已禁用本地密码登录。 */
    LOCAL_LOGIN_DISABLED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.LOCAL_LOGIN_DISABLED,
            ErrorMessages.LOCAL_LOGIN_DISABLED,
            ErrorHints.LOCAL_LOGIN_DISABLED),

    /** 操作会导致用户没有任何可用登录方式。 */
    LOCAL_LOGIN_LAST_METHOD_REQUIRED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.LOCAL_LOGIN_LAST_METHOD_REQUIRED,
            ErrorMessages.LOCAL_LOGIN_LAST_METHOD_REQUIRED,
            ErrorHints.LOCAL_LOGIN_LAST_METHOD_REQUIRED),

    /** 仍有用户仅依赖该第三方平台登录。 */
    THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN,
            ErrorMessages.THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN,
            ErrorHints.THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN),

    /** 系统已完成首次初始化。 */
    SYSTEM_ALREADY_INITIALIZED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.SYSTEM_ALREADY_INITIALIZED,
            ErrorMessages.SYSTEM_ALREADY_INITIALIZED,
            ErrorHints.SYSTEM_ALREADY_INITIALIZED),

    /** 第三方登录平台未配置或已停用。 */
    THIRD_PARTY_PROVIDER_NOT_FOUND(
            ErrorStatusCodes.NOT_FOUND,
            ErrorCode.THIRD_PARTY_PROVIDER_NOT_FOUND,
            ErrorMessages.THIRD_PARTY_PROVIDER_NOT_FOUND,
            ErrorHints.THIRD_PARTY_PROVIDER_NOT_FOUND),

    /** 第三方登录平台标识已被占用。 */
    THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS,
            ErrorMessages.THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS,
            ErrorHints.THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS),

    /** 第三方登录平台标识创建后不可修改。 */
    THIRD_PARTY_PROVIDER_CODE_IMMUTABLE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_PROVIDER_CODE_IMMUTABLE,
            ErrorMessages.THIRD_PARTY_PROVIDER_CODE_IMMUTABLE,
            ErrorHints.THIRD_PARTY_PROVIDER_CODE_IMMUTABLE),

    /** 第三方登录平台仍被用户绑定。 */
    THIRD_PARTY_PROVIDER_IN_USE(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.THIRD_PARTY_PROVIDER_IN_USE,
            ErrorMessages.THIRD_PARTY_PROVIDER_IN_USE,
            ErrorHints.THIRD_PARTY_PROVIDER_IN_USE),

    /** 第三方登录平台配置无效。 */
    THIRD_PARTY_PROVIDER_CONFIG_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_PROVIDER_CONFIG_INVALID,
            ErrorMessages.THIRD_PARTY_PROVIDER_CONFIG_INVALID,
            ErrorHints.THIRD_PARTY_PROVIDER_CONFIG_INVALID),

    /** 第三方客户端密钥无法解密。 */
    THIRD_PARTY_CLIENT_SECRET_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_CLIENT_SECRET_INVALID,
            ErrorMessages.THIRD_PARTY_CLIENT_SECRET_INVALID,
            ErrorHints.THIRD_PARTY_CLIENT_SECRET_INVALID),

    /** 第三方授权 state 无效、已过期或已使用。 */
    THIRD_PARTY_AUTH_STATE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_AUTH_STATE_INVALID,
            ErrorMessages.THIRD_PARTY_AUTH_STATE_INVALID,
            ErrorHints.THIRD_PARTY_AUTH_STATE_INVALID),

    /** 第三方平台认证失败。 */
    THIRD_PARTY_AUTH_FAILED(
            ErrorStatusCodes.BAD_GATEWAY,
            ErrorCode.THIRD_PARTY_AUTH_FAILED,
            ErrorMessages.THIRD_PARTY_AUTH_FAILED,
            ErrorHints.THIRD_PARTY_AUTH_FAILED),

    /** 第三方平台应用缺少接口或数据权限。 */
    THIRD_PARTY_AUTH_PERMISSION_DENIED(
            ErrorStatusCodes.BAD_GATEWAY,
            ErrorCode.THIRD_PARTY_AUTH_PERMISSION_DENIED,
            ErrorMessages.THIRD_PARTY_AUTH_PERMISSION_DENIED,
            ErrorHints.THIRD_PARTY_AUTH_PERMISSION_DENIED),

    /** 服务器出口 IP 不在第三方平台可信 IP 白名单中。 */
    THIRD_PARTY_AUTH_IP_NOT_ALLOWED(
            ErrorStatusCodes.BAD_GATEWAY,
            ErrorCode.THIRD_PARTY_AUTH_IP_NOT_ALLOWED,
            ErrorMessages.THIRD_PARTY_AUTH_IP_NOT_ALLOWED,
            ErrorHints.THIRD_PARTY_AUTH_IP_NOT_ALLOWED),

    /** 第三方平台客户端配置无效。 */
    THIRD_PARTY_AUTH_CLIENT_INVALID(
            ErrorStatusCodes.BAD_GATEWAY,
            ErrorCode.THIRD_PARTY_AUTH_CLIENT_INVALID,
            ErrorMessages.THIRD_PARTY_AUTH_CLIENT_INVALID,
            ErrorHints.THIRD_PARTY_AUTH_CLIENT_INVALID),

    /** 第三方授权码无效或已过期。 */
    THIRD_PARTY_AUTH_CODE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_AUTH_CODE_INVALID,
            ErrorMessages.THIRD_PARTY_AUTH_CODE_INVALID,
            ErrorHints.THIRD_PARTY_AUTH_CODE_INVALID),

    /** 第三方平台授权范围配置无效。 */
    THIRD_PARTY_AUTH_SCOPE_INVALID(
            ErrorStatusCodes.BAD_GATEWAY,
            ErrorCode.THIRD_PARTY_AUTH_SCOPE_INVALID,
            ErrorMessages.THIRD_PARTY_AUTH_SCOPE_INVALID,
            ErrorHints.THIRD_PARTY_AUTH_SCOPE_INVALID),

    /** 第三方平台授权请求无效。 */
    THIRD_PARTY_AUTH_REQUEST_INVALID(
            ErrorStatusCodes.BAD_GATEWAY,
            ErrorCode.THIRD_PARTY_AUTH_REQUEST_INVALID,
            ErrorMessages.THIRD_PARTY_AUTH_REQUEST_INVALID,
            ErrorHints.THIRD_PARTY_AUTH_REQUEST_INVALID),

    /** 用户取消第三方授权。 */
    THIRD_PARTY_AUTH_DENIED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_AUTH_DENIED,
            ErrorMessages.THIRD_PARTY_AUTH_DENIED,
            ErrorHints.THIRD_PARTY_AUTH_DENIED),

    /** 第三方账号尚未绑定本地账号。 */
    THIRD_PARTY_ACCOUNT_NOT_BOUND(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_ACCOUNT_NOT_BOUND,
            ErrorMessages.THIRD_PARTY_ACCOUNT_NOT_BOUND,
            ErrorHints.THIRD_PARTY_ACCOUNT_NOT_BOUND),

    /** 第三方身份已绑定到其他账号。 */
    THIRD_PARTY_IDENTITY_ALREADY_BOUND(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.THIRD_PARTY_IDENTITY_ALREADY_BOUND,
            ErrorMessages.THIRD_PARTY_IDENTITY_ALREADY_BOUND,
            ErrorHints.THIRD_PARTY_IDENTITY_ALREADY_BOUND),

    /** 当前账号已绑定该平台。 */
    THIRD_PARTY_PROVIDER_ALREADY_BOUND(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.THIRD_PARTY_PROVIDER_ALREADY_BOUND,
            ErrorMessages.THIRD_PARTY_PROVIDER_ALREADY_BOUND,
            ErrorHints.THIRD_PARTY_PROVIDER_ALREADY_BOUND),

    /** 一次性登录交换码无效。 */
    THIRD_PARTY_EXCHANGE_CODE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.THIRD_PARTY_EXCHANGE_CODE_INVALID,
            ErrorMessages.THIRD_PARTY_EXCHANGE_CODE_INVALID,
            ErrorHints.THIRD_PARTY_EXCHANGE_CODE_INVALID),

    /** 请求频率超过当前限流策略。 */
    REQUEST_RATE_LIMITED(
            ErrorStatusCodes.TOO_MANY_REQUESTS,
            ErrorCode.REQUEST_RATE_LIMITED,
            ErrorMessages.REQUEST_RATE_LIMITED,
            ErrorHints.REQUEST_RATE_LIMITED),

    SECOND_FACTOR_DISABLED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.SECOND_FACTOR_DISABLED,
            ErrorMessages.SECOND_FACTOR_DISABLED,
            ErrorHints.SECOND_FACTOR_DISABLED),

    SECOND_FACTOR_REQUIRED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.SECOND_FACTOR_REQUIRED,
            ErrorMessages.SECOND_FACTOR_REQUIRED,
            ErrorHints.SECOND_FACTOR_REQUIRED),

    SECOND_FACTOR_SETUP_REQUIRED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.SECOND_FACTOR_SETUP_REQUIRED,
            ErrorMessages.SECOND_FACTOR_SETUP_REQUIRED,
            ErrorHints.SECOND_FACTOR_SETUP_REQUIRED),

    SECOND_FACTOR_CODE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SECOND_FACTOR_CODE_INVALID,
            ErrorMessages.SECOND_FACTOR_CODE_INVALID,
            ErrorHints.SECOND_FACTOR_CODE_INVALID),

    SECOND_FACTOR_SECRET_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SECOND_FACTOR_SECRET_INVALID,
            ErrorMessages.SECOND_FACTOR_SECRET_INVALID,
            ErrorHints.SECOND_FACTOR_SECRET_INVALID),

    SECOND_FACTOR_ALREADY_ENABLED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.SECOND_FACTOR_ALREADY_ENABLED,
            ErrorMessages.SECOND_FACTOR_ALREADY_ENABLED,
            ErrorHints.SECOND_FACTOR_ALREADY_ENABLED),

    SECOND_FACTOR_REQUIRED_BY_ROLE(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.SECOND_FACTOR_REQUIRED_BY_ROLE,
            ErrorMessages.SECOND_FACTOR_REQUIRED_BY_ROLE,
            ErrorHints.SECOND_FACTOR_REQUIRED_BY_ROLE),

    SECOND_FACTOR_LAST_FACTOR_REQUIRED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.SECOND_FACTOR_LAST_FACTOR_REQUIRED,
            ErrorMessages.SECOND_FACTOR_LAST_FACTOR_REQUIRED,
            ErrorHints.SECOND_FACTOR_LAST_FACTOR_REQUIRED),

    RECOVERY_CODE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.RECOVERY_CODE_INVALID,
            ErrorMessages.RECOVERY_CODE_INVALID,
            ErrorHints.RECOVERY_CODE_INVALID),

    RECOVERY_CODES_NOT_GENERATED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.RECOVERY_CODES_NOT_GENERATED,
            ErrorMessages.RECOVERY_CODES_NOT_GENERATED,
            ErrorHints.RECOVERY_CODES_NOT_GENERATED),

    PASSKEY_DISABLED(
            ErrorStatusCodes.FORBIDDEN,
            ErrorCode.PASSKEY_DISABLED,
            ErrorMessages.PASSKEY_DISABLED,
            ErrorHints.PASSKEY_DISABLED),

    PASSKEY_CONFIG_INVALID(
            ErrorStatusCodes.INTERNAL_SERVER_ERROR,
            ErrorCode.PASSKEY_CONFIG_INVALID,
            ErrorMessages.PASSKEY_CONFIG_INVALID,
            ErrorHints.PASSKEY_CONFIG_INVALID),

    PASSKEY_CHALLENGE_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.PASSKEY_CHALLENGE_INVALID,
            ErrorMessages.PASSKEY_CHALLENGE_INVALID,
            ErrorHints.PASSKEY_CHALLENGE_INVALID),

    PASSKEY_VERIFICATION_FAILED(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.PASSKEY_VERIFICATION_FAILED,
            ErrorMessages.PASSKEY_VERIFICATION_FAILED,
            ErrorHints.PASSKEY_VERIFICATION_FAILED),

    PASSKEY_CREDENTIAL_NOT_FOUND(
            ErrorStatusCodes.NOT_FOUND,
            ErrorCode.PASSKEY_CREDENTIAL_NOT_FOUND,
            ErrorMessages.PASSKEY_CREDENTIAL_NOT_FOUND,
            ErrorHints.PASSKEY_CREDENTIAL_NOT_FOUND),

    PASSKEY_CREDENTIAL_LIMIT_EXCEEDED(
            ErrorStatusCodes.CONFLICT,
            ErrorCode.PASSKEY_CREDENTIAL_LIMIT_EXCEEDED,
            ErrorMessages.PASSKEY_CREDENTIAL_LIMIT_EXCEEDED,
            ErrorHints.PASSKEY_CREDENTIAL_LIMIT_EXCEEDED),

    SECOND_FACTOR_INTERACTIVE_UNAVAILABLE(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SECOND_FACTOR_INTERACTIVE_UNAVAILABLE,
            ErrorMessages.SECOND_FACTOR_INTERACTIVE_UNAVAILABLE,
            ErrorHints.SECOND_FACTOR_INTERACTIVE_UNAVAILABLE),

    SECOND_FACTOR_VERIFICATION_SESSION_INVALID(
            ErrorStatusCodes.BAD_REQUEST,
            ErrorCode.SECOND_FACTOR_VERIFICATION_SESSION_INVALID,
            ErrorMessages.SECOND_FACTOR_VERIFICATION_SESSION_INVALID,
            ErrorHints.SECOND_FACTOR_VERIFICATION_SESSION_INVALID);

    /** 响应中的数字 code；HTTP 出口同时使用它设置响应状态。 */
    private final int code;

    /** 稳定的业务标识；同一标识可以拥有不同场景模板。 */
    private final ErrorCode errorCode;

    /** 模板的默认失败原因，组装具体错误时可由业务上下文覆盖。 */
    private final String message;

    /** 模板的默认恢复建议，组装具体错误时可由业务上下文覆盖。 */
    private final String hint;

    /**
     * 按业务码获取同名默认模板；每个 ErrorCode 必须有同名 ErrorType。
     *
     * <p>例如 BAD_REQUEST 返回通用参数错误，不会隐式选择共用该业务码的结果快照模板。
     *
     * @param errorCode 非空的业务错误标识
     */
    public static ErrorType defaultFor(ErrorCode errorCode) {
        return valueOf(errorCode.name());
    }
}
