/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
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
    'Back up the database and stop the backend. Follow the upgrade steps in docs/getting-started.md before restarting. If you are not an administrator, contact your maintainer.',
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
    CLIENT_VERSION_INVALID: 'The client version header is missing or invalid',
    CLIENT_VERSION_UNSUPPORTED: 'The client version is below the minimum requirement',
    SQL_TERMINATION_UNCONFIRMED:
      'Cancellation was requested, but database task termination is unconfirmed',
    MODEL_EXECUTION_FAILED: 'The model request failed',
    TABLE_HIDDEN: 'This table is hidden and cannot be queried',
    TABLE_NOT_SYNCHRONIZED: 'The table has not been synchronized',
    COLUMN_NOT_SYNCHRONIZED: 'The column has not been synchronized or does not exist',
    NO_ACTIVE_DATASOURCE: 'No active data source is available',
    UNSUPPORTED_DATASOURCE_TYPE: 'This data source type is not supported',
    DATASOURCE_CONNECTION_FAILED: 'Datasource connection validation failed',
    DATASOURCE_PASSWORD_INVALID:
      'Stored datasource password cannot be read. Re-enter the password in Data Sources and save.',
    DATASOURCE_URL_INVALID:
      'Stored JDBC connection URL cannot be read. Re-enter the connection URL in Data Sources and save.',
    MODEL_API_KEY_INVALID:
      'Stored model API key cannot be read. Re-enter the API key in Model Configuration and save.',
    JDBC_DRIVER_NOT_FOUND: 'The required JDBC driver is not installed',
    JDBC_DRIVER_COORDINATES_INVALID: 'Invalid or unsupported Maven coordinates',
    JDBC_DRIVER_ARTIFACT_NOT_FOUND:
      'The Maven artifact was not found in the configured repositories',
    JDBC_DRIVER_RESOLVE_FAILED:
      'Failed to access the Maven repository. Check the network and retry.',
    JDBC_DRIVER_INSTALL_INTERRUPTED:
      'The JDBC driver installation was interrupted by a service restart. Retry.',
    JDBC_DRIVER_INVALID: 'The dependency is not a valid JDBC driver package',
    JDBC_DRIVER_CLASS_REQUIRED: 'Multiple JDBC driver classes were found; select one',
    JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED:
      'JDBC driver runtime extension is disabled in this deployment; only built-in drivers are available',
    JDBC_DRIVER_IN_USE: 'The JDBC driver is still used by data sources and cannot be deleted',
    JDBC_DRIVER_LOAD_FAILED: 'Failed to load the JDBC driver class',
    JDBC_DRIVER_STORAGE_FAILED: 'Failed to read or write JDBC driver files',
    INVALID_RELATION_TYPE: 'Invalid relation type',
    DATA_CONFLICT: 'Please try again later.',
    METRIC_SOURCE_MISSING: 'Configure a source table for this metric before searching again.',
    METRIC_KEY_DUPLICATE:
      'Multiple active metrics share the same key in this data source. Contact an administrator.',
    METRIC_RESOLUTION_STALE:
      'The metric definition was not resolved or has changed. Read it again.',
    METRIC_DEFINITION_REFERENCED:
      'The metric definition is still referenced by other metrics and cannot be deleted.',
    METRIC_SEARCH_LIMIT_EXCEEDED:
      'A search can resolve at most 32 metrics. Split your question and try again.',
    METRIC_CANDIDATE_LIMIT_EXCEEDED:
      'Too many matching metrics. Use a more specific name or the full metric key.',
    METRIC_DEPENDENCY_LIMIT_EXCEEDED: 'Metric dependencies exceed the allowed number of nodes',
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
    SQL_SUBQUERY_ALIAS_REQUIRED:
      'Specify an alias for each output expression containing a row-filtered subquery.',
    SQL_FEEDBACK_INVALID_VOTE: 'Choose like, dislike or remove your rating.',
    SQL_FEEDBACK_UNAVAILABLE:
      'Unable to verify this SQL execution or your access. Refresh the evidence.',
    LEGACY_EXPORT_DOWNLOAD_FORBIDDEN:
      'Only super administrators can download legacy exports. Run the query and export again.',
    ROW_POLICY_COLUMN_UNAVAILABLE:
      'The row filter column is missing or unavailable. Choose an available column.',
    ROW_POLICY_TYPE_UNSUPPORTED:
      'Row filters require a text or integer column. Current user ID requires an integer column.',
    ROW_POLICY_VALUE_INVALID:
      'Provide non-blank, distinct row filter values and exactly one value for EQ.',
    ROW_POLICY_INTEGER_INVALID:
      'Fixed row filter values for integer columns must be signed 64-bit integers.',
    ROW_POLICY_LIMIT_EXCEEDED:
      'Row filter limits exceeded. Use up to 64 conditions per table, 1000 values per set, 512 characters per value and 4096 parameters per table or query.',
    ROW_POLICY_INVALID: 'Invalid row policy. Check the conditions, columns and values.',
    ROW_POLICY_UNAVAILABLE: 'Row permissions are missing or invalid. Contact an administrator.',
    ROW_IDENTITY_UNAVAILABLE: 'The current identity cannot be resolved for row permissions.',
    ROW_SCOPE_CHANGED: 'Row permissions have changed. Run the query again.',
    ROLE_DATA_SCOPE_INCOMPLETE:
      'Provide hidden columns and row permissions for exactly the tables being granted.',
    ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE:
      'To grant a new table, configure its column and row permissions in the data scope.',
    ROLE_DATA_SCOPE_CHANGED: 'Data permissions have changed. Reopen the data scope dialog.',
    ROLE_HAS_ACTIVE_INVITE_CODES:
      'The role still has active invite codes. Confirm whether to disable them together.',
    RELATION_ALREADY_EXISTS: 'A relation with the same tables and join columns already exists.',
    RELATION_METADATA_INVALID: 'The relation references unavailable table or column metadata.',
    DOMAIN_NAME_ALREADY_EXISTS: 'The domain name already exists. Choose another name.',
    DOMAIN_DEFAULT_PROTECTED: 'The default domain cannot be renamed or deleted.',
    DOMAIN_IN_USE: 'The domain is still referenced by tables and cannot be deleted.',
    USERNAME_ALREADY_EXISTS: 'The username is already taken. Please choose another one.',
    INVALID_OLD_PASSWORD: 'The current password is incorrect',
    PASSWORD_RESET_UNSUPPORTED:
      'Password reset is not supported for accounts without a local password hash',
    INVITE_CODE_INVALID: 'The invite code is invalid or expired. Please check and try again.',
    INVITE_CODE_USAGE_CONFLICT: 'The invite code is being used. Please try again later.',
    METRIC_CLARIFICATION_REQUIRED: 'Metric selection requires clarification first',
    BOUND_DATASOURCE_UNAVAILABLE: 'The data source bound to this session is no longer available',
    BOUND_MODEL_UNAVAILABLE: 'The model bound to this session is unavailable',
    METHOD_NOT_ALLOWED: 'The request method is not supported',
    UNSUPPORTED_MEDIA_TYPE: 'Unsupported request content type',
    NOT_ACCEPTABLE: 'No response media type acceptable to the client is available',
    PAYLOAD_TOO_LARGE: 'The request or file exceeds the size limit',
    RESULT_UNAVAILABLE: 'The result has expired or is unavailable',
    RESULT_LIMIT_EXCEEDED: 'The result exceeds the configured row or file size limits',
    TOOL_NOT_FOUND: 'Tool not found',
    TOOL_PARAMETER_MISSING: 'Missing required tool parameter',
    TOOL_PARAMETER_INVALID: 'Invalid tool parameter type',
    PYTHON_TIMEOUT: 'Python execution timed out',
    PYTHON_CANCELLED: 'Python execution was cancelled',
    PYTHON_RESULT_LIMIT: 'Python result exceeds the configured row or column limits',
    PYTHON_ANALYSIS_FAILED: 'Python analysis execution failed',
    PYTHON_BUSY: 'Python execution capacity is busy. Please try again later.',
    CSV_NOT_CONFIGURED: 'CSV import is not configured correctly',
    CSV_DATASOURCE_DISABLED: 'The CSV data source is disabled',
    CSV_DATASOURCE_MANAGED:
      'The CSV managed datasource is configured by the administrator and cannot be changed',
    CSV_FILE_INVALID: 'Invalid CSV file',
    CSV_SCHEMA_INVALID: 'Invalid CSV schema',
    CSV_TASK_NOT_FOUND: 'CSV import task not found',
    CSV_TASK_STATE_CONFLICT: 'The CSV task state changed. Please refresh and try again.',
    CSV_TASK_OPERATION_NOT_ALLOWED: 'The CSV task state does not allow this operation',
    CSV_TASK_DATASOURCE_MISMATCH: 'The CSV task does not belong to this data source',
    CSV_TABLE_NOT_READY: 'The CSV table is not ready yet',
    CSV_TABLE_DATASOURCE_MISMATCH: 'The CSV table does not belong to this data source',
    CSV_TABLE_REFERENCED: 'The CSV table is still referenced and cannot be changed',
    CSV_DELETE_FAILED: 'Failed to delete CSV data',
    SCHEMA_READ_FAILED: 'Failed to read database schema',
    UNSUPPORTED_MODEL_PROVIDER: 'This model provider is not supported',
    MODEL_PROVIDER_UNAVAILABLE: 'The model provider is unavailable',
    MODEL_ENDPOINT_DISABLED: 'The model endpoint is disabled',
    MODEL_AUTHENTICATION_FAILED: 'Model authentication failed',
    MODEL_NOT_CONFIGURED: 'No model is configured',
    DATA_SERVICE_UNAVAILABLE: 'The data service is unavailable',
    OPERATION_FAILED: 'Operation failed',
    SQL_EXECUTION_FAILED: 'SQL execution failed',
    DATA_ACCESS_FAILED: 'Data access failed',
    INTERNAL_ERROR: 'Internal server error',
    REQUEST_FAILED: 'Request failed',
    STREAM_INTERRUPTED: 'Response interrupted',
    LOGIN_RATE_LIMITED: 'Too many failed login attempts. Please try again later.',
    INVALID_CREDENTIALS: 'Incorrect username or password',
    ACCOUNT_DISABLED: 'The account is disabled. Please contact an administrator',
    LOCAL_LOGIN_DISABLED:
      'Local password sign-in is disabled for this account. Please use a third-party account.',
    LOCAL_LOGIN_LAST_METHOD_REQUIRED: 'At least one usable sign-in method must remain.',
    THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN:
      'Some users can only sign in with this provider, so it cannot be disabled.',
    PASSWORD_CHANGE_REQUIRED: 'Please change your password before continuing.',
    SYSTEM_ALREADY_INITIALIZED: 'The system has already been initialized. Please sign in.',
    THIRD_PARTY_PROVIDER_NOT_FOUND: 'This third-party sign-in provider is not available',
    THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS: 'The provider code is already in use',
    THIRD_PARTY_PROVIDER_CODE_IMMUTABLE: 'The provider code cannot be changed after creation',
    THIRD_PARTY_PROVIDER_IN_USE:
      'This provider still has user bindings. Unbind them first or disable the provider.',
    THIRD_PARTY_PROVIDER_CONFIG_INVALID: 'The third-party provider configuration is invalid',
    THIRD_PARTY_CLIENT_SECRET_INVALID:
      'The saved client secret cannot be read. Save the secret again.',
    THIRD_PARTY_AUTH_STATE_INVALID:
      'The third-party authorization state is invalid or expired. Please try again.',
    THIRD_PARTY_AUTH_FAILED: 'Third-party authentication failed. Please try again later.',
    THIRD_PARTY_AUTH_PERMISSION_DENIED:
      'The third-party provider app lacks the required permissions. Contact an administrator to check the provider permissions.',
    THIRD_PARTY_AUTH_IP_NOT_ALLOWED:
      'The server outbound IP is not in the third-party provider trusted IP allowlist. Contact an administrator to configure the allowlist.',
    THIRD_PARTY_AUTH_CLIENT_INVALID:
      'The third-party provider client configuration is invalid. Contact an administrator to check the Client ID, Secret, and callback URL/trusted domain.',
    THIRD_PARTY_AUTH_CODE_INVALID:
      'The third-party authorization code is invalid or expired. Please start sign-in again.',
    THIRD_PARTY_AUTH_SCOPE_INVALID:
      'The third-party provider scope configuration is invalid. Contact an administrator to check the scopes.',
    THIRD_PARTY_AUTH_REQUEST_INVALID:
      'The third-party authorization request is invalid. Contact an administrator to check the provider configuration.',
    THIRD_PARTY_AUTH_DENIED: 'Third-party authorization was cancelled',
    THIRD_PARTY_ACCOUNT_NOT_BOUND:
      'This third-party account is not bound to a local account. Sign in with your local account and bind it first.',
    THIRD_PARTY_IDENTITY_ALREADY_BOUND:
      'This third-party account is already bound to another local account',
    THIRD_PARTY_PROVIDER_ALREADY_BOUND:
      'Your account already has a binding for this provider. Unbind it before binding another account.',
    THIRD_PARTY_EXCHANGE_CODE_INVALID:
      'The third-party sign-in exchange code is invalid or expired. Please sign in again.',
    SECOND_FACTOR_DISABLED: 'Second-factor authentication is disabled for this deployment',
    SECOND_FACTOR_REQUIRED: 'A second-factor verification is required',
    SECOND_FACTOR_SETUP_REQUIRED: 'Please bind a second factor before this operation',
    SECOND_FACTOR_CODE_INVALID: 'The verification code is invalid, expired, or already used',
    SECOND_FACTOR_SECRET_INVALID: 'The stored second-factor secret cannot be read',
    SECOND_FACTOR_ALREADY_ENABLED: 'TOTP is already enabled',
    SECOND_FACTOR_REQUIRED_BY_ROLE: 'The current role requires two-factor authentication',
    SECOND_FACTOR_LAST_FACTOR_REQUIRED: 'At least one second factor must remain enabled',
    RECOVERY_CODE_INVALID: 'The recovery code is invalid or already used',
    RECOVERY_CODES_NOT_GENERATED: 'Recovery codes have not been generated',
    PASSKEY_DISABLED: 'Passkey authentication is not enabled',
    PASSKEY_CONFIG_INVALID: 'Passkey configuration is invalid',
    PASSKEY_CHALLENGE_INVALID: 'The Passkey challenge is invalid or expired',
    PASSKEY_VERIFICATION_FAILED: 'Passkey verification failed',
    PASSKEY_CREDENTIAL_NOT_FOUND: 'Passkey credential not found',
    PASSKEY_CREDENTIAL_LIMIT_EXCEEDED: 'The Passkey credential limit has been reached',
    SECOND_FACTOR_INTERACTIVE_UNAVAILABLE:
      'No interactive channel is available for two-factor verification',
    SECOND_FACTOR_VERIFICATION_SESSION_INVALID: 'The verification session is invalid or expired',
    REQUEST_RATE_LIMITED: 'Too many requests. Please try again later.',
  },
};

export default errors;
