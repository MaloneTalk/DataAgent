/*
 * Copyright (C) 2026 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

const errors = {
  requestFailed: 'Request failed',
  networkError: 'Network error',
  sessionExpired: 'Your session has expired. Please sign in again.',
  loadFailed: 'Failed to load',
  streamInterrupted:
    'The response was interrupted unexpectedly. The task result is unconfirmed. Please try again later.',
  schemaUpgradeTitle: 'Database upgrade required',
  schemaUpgradeConfirm: 'Got it',
  schemaUpgradeContent:
    'The service database schema is outdated. Please complete the database upgrade first.',
  codes: {
    BAD_REQUEST: 'Invalid request parameters',
    UNAUTHORIZED: 'Your session has expired. Please sign in again.',
    VALIDATION_FAILED: 'Some fields failed validation',
    SQL_NOT_ALLOWED: 'The SQL statement does not meet security requirements',
    RESOURCE_NOT_FOUND: 'The requested resource does not exist or is not accessible',
    FORBIDDEN: 'You do not have permission to access this resource',
    REQUEST_CANCELLED: 'The request was cancelled',
    REQUEST_TIMEOUT: 'The request timed out',
    QUERY_TIMEOUT: 'The database query timed out',
    PYTHON_EXECUTION_FAILED: 'Python execution failed',
    PYTHON_CAPACITY_EXCEEDED: 'Python execution capacity is exhausted. Please try again later.',
    SQL_SYNTAX_UNSUPPORTED: 'The SQL syntax is invalid or unsupported',
    SCHEMA_UPGRADE_REQUIRED: 'The service database schema is outdated and needs an upgrade',
    CLI_VERSION_INVALID: 'The CLI version header is missing or invalid',
    CLI_VERSION_UNSUPPORTED: 'The CLI version is below the minimum requirement',
    SQL_TERMINATION_UNCONFIRMED:
      'Cancellation was requested, but database task termination is unconfirmed',
    MODEL_EXECUTION_FAILED: 'The model request failed',
    TABLE_HIDDEN: 'This table is hidden and cannot be queried',
    NO_ACTIVE_DATASOURCE: 'No active data source is available',
    UNSUPPORTED_DATASOURCE_TYPE: 'This data source type is not supported',
    JDBC_DRIVER_NOT_FOUND: 'The JDBC driver for this database is not bundled in the backend',
    INVALID_RELATION_TYPE: 'Invalid relation type',
    DATA_CONFLICT: 'Please try again later.',
    METRIC_KEY_DUPLICATE:
      'Multiple active metrics share the same key in this data source. Contact an administrator.',
    MCP_SERVER_NAME_ALREADY_EXISTS: 'The MCP server name already exists. Choose another name.',
    MODEL_CONFIG_NAME_ALREADY_EXISTS:
      'The model configuration name already exists. Choose another name.',
    MODEL_ENDPOINT_NAME_ALREADY_EXISTS:
      'The model endpoint name already exists. Choose another name.',
    MODEL_ENDPOINT_REFERENCED:
      'The model endpoint is referenced by model configurations and cannot be deleted.',
    USER_PAT_LIMIT_EXCEEDED: 'The active personal access token limit has been reached.',
    ROLE_NAME_ALREADY_EXISTS: 'The role name already exists. Choose another name.',
    ROLE_REFERENCED_BY_USERS: 'The role is still assigned to users and cannot be deleted.',
    ROLE_HAS_ACTIVE_INVITE_CODES:
      'The role still has active invite codes. Confirm whether to disable them together.',
    RELATION_ALREADY_EXISTS: 'A relation with the same tables and join columns already exists.',
    RELATION_METADATA_INVALID: 'The relation references unavailable table or column metadata.',
    DOMAIN_NAME_ALREADY_EXISTS: 'The domain name already exists. Choose another name.',
    DOMAIN_DEFAULT_PROTECTED: 'The default domain cannot be renamed or deleted.',
    DOMAIN_IN_USE: 'The domain is still referenced by tables and cannot be deleted.',
    USERNAME_ALREADY_EXISTS: 'The username is already taken. Please choose another one.',
    INVITE_CODE_INVALID: 'The invite code is invalid or expired. Please check and try again.',
    INVITE_CODE_USAGE_CONFLICT: 'The invite code is being used. Please try again later.',
    METRIC_CLARIFICATION_REQUIRED: 'Metric selection requires clarification first',
    BOUND_DATASOURCE_UNAVAILABLE: 'The data source bound to this session is no longer available',
    METHOD_NOT_ALLOWED: 'The request method is not supported',
    UNSUPPORTED_MEDIA_TYPE: 'Unsupported request content type',
    NOT_ACCEPTABLE: 'No response media type acceptable to the client is available',
    PAYLOAD_TOO_LARGE: 'The request or file exceeds the size limit',
    CSV_NOT_CONFIGURED: 'CSV import is not configured correctly',
    CSV_DATASOURCE_DISABLED: 'The CSV data source is disabled',
    CSV_FILE_INVALID: 'Invalid CSV file',
    CSV_SCHEMA_INVALID: 'Invalid CSV schema',
    CSV_TASK_NOT_FOUND: 'CSV import task not found',
    CSV_TASK_STATE_CONFLICT: 'CSV import task state conflict',
    CSV_TABLE_NOT_READY: 'The CSV table is not ready yet',
    CSV_TABLE_REFERENCED: 'The CSV table is still referenced and cannot be changed',
    CSV_DELETE_FAILED: 'Failed to delete CSV data',
    SCHEMA_READ_FAILED: 'Failed to read database schema',
    MODEL_PROVIDER_UNAVAILABLE: 'The model provider is unavailable',
    MODEL_AUTHENTICATION_FAILED: 'Model authentication failed',
    MODEL_NOT_CONFIGURED: 'No model is configured',
    DATA_SERVICE_UNAVAILABLE: 'The data service is unavailable',
    OPERATION_FAILED: 'Operation failed',
    SQL_EXECUTION_FAILED: 'SQL execution failed',
    DATA_ACCESS_FAILED: 'Data access failed',
    INTERNAL_ERROR: 'Internal server error',
    REQUEST_FAILED: 'Request failed',
    STREAM_INTERRUPTED: 'Response interrupted',
  },
};

export default errors;
