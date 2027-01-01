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

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 面向调用方的失败原因常量；只说明发生了什么，后续处理动作由 ErrorHints 提供。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ErrorMessages {
    /** 请求参数或字段校验失败时共用的默认原因。 */
    public static final String INVALID_REQUEST_PARAMETERS = "Invalid request parameters.";

    /** 缺少有效凭证或当前用户不可用。 */
    public static final String UNAUTHORIZED = "Authentication is required.";

    /** SQL 未通过安全检查。 */
    public static final String SQL_NOT_ALLOWED =
            "The SQL statement does not meet the security requirements.";

    /** 请求的资源不存在或不可访问。 */
    public static final String RESOURCE_NOT_FOUND = "Resource not found.";

    /** 当前身份没有访问资源或执行操作的权限。 */
    public static final String FORBIDDEN = "Access is forbidden.";

    /** 请求被取消，不代表应自动启动下一次执行。 */
    public static final String REQUEST_CANCELLED = "The request was cancelled.";

    /** 请求执行超过允许时限。 */
    public static final String REQUEST_TIMEOUT = "The request timed out.";

    /** 数据库查询执行超时。 */
    public static final String QUERY_TIMEOUT = "The database query timed out.";

    /** Python 代码、输入或子进程执行失败。 */
    public static final String PYTHON_EXECUTION_FAILED = "Python execution failed.";

    /** Python 并发许可已用尽，本次计算尚未开始。 */
    public static final String PYTHON_CAPACITY_EXCEEDED =
            "The Python execution capacity is currently exhausted.";

    /** Python 分析执行超时。 */
    public static final String PYTHON_TIMEOUT = "Python execution timed out.";

    /** Python 分析被取消。 */
    public static final String PYTHON_CANCELLED = "Python execution was cancelled.";

    /** Python 分析代码、输入或输出不符合要求。 */
    public static final String PYTHON_ANALYSIS_FAILED = "Python analysis execution failed.";

    /** Python 分析结果超过行数或列数限制。 */
    public static final String PYTHON_RESULT_LIMIT =
            "Python result exceeds the configured row or column limits.";

    /** Python 分析并发许可已用尽。 */
    public static final String PYTHON_BUSY = "Python execution capacity is currently busy.";

    /** SQL 语法非法或不在支持范围内。 */
    public static final String SQL_SYNTAX_UNSUPPORTED = "SQL syntax is invalid or unsupported.";

    /** 应用数据库结构落后于当前服务版本。 */
    public static final String SCHEMA_UPGRADE_REQUIRED = "The service database schema is outdated.";

    /** 客户端 User-Agent 版本缺失或格式非法。 */
    public static final String CLIENT_VERSION_INVALID =
            "A valid data-agent-cli/<version> or data-agent-dsh/<version> User-Agent is required.";

    /** 客户端版本低于服务端最低要求。 */
    public static final String CLIENT_VERSION_UNSUPPORTED =
            "The client version is below the minimum required version.";

    /** 取消已请求，但数据库任务终止尚未确认。 */
    public static final String SQL_TERMINATION_UNCONFIRMED =
            "Cancellation was requested, but database task termination could not be confirmed.";

    /** 模型请求执行失败。 */
    public static final String MODEL_EXECUTION_FAILED = "The model request failed.";

    /** 语义表已隐藏，不能参与当前查询。 */
    public static final String TABLE_HIDDEN = "The table is hidden and cannot be queried.";

    /** 表尚未从数据源同步。 */
    public static final String TABLE_NOT_SYNCHRONIZED =
            "The table has not been synchronized from the datasource.";

    /** 字段尚未同步或不存在。 */
    public static final String COLUMN_NOT_SYNCHRONIZED =
            "The column has not been synchronized or does not exist.";

    /** 当前没有可用的启用数据源。 */
    public static final String NO_ACTIVE_DATASOURCE = "No active datasource is available.";

    /** 数据源类型不在支持范围内。 */
    public static final String UNSUPPORTED_DATASOURCE_TYPE = "Datasource type is not supported.";

    /** 数据源连接验证失败。 */
    public static final String DATASOURCE_CONNECTION_FAILED =
            "Datasource connection validation failed.";

    /** 区分无法读取的凭证，错误信息不包含凭证内容。 */
    public static final String DATASOURCE_PASSWORD_INVALID =
            "Stored datasource password cannot be read.";

    public static final String DATASOURCE_URL_INVALID =
            "Stored JDBC connection URL cannot be read.";
    public static final String MODEL_API_KEY_INVALID = "Stored model API key cannot be read.";

    /** 后端未安装对应数据库的 JDBC 驱动。 */
    public static final String JDBC_DRIVER_NOT_FOUND = "The required JDBC driver is not installed.";

    /** Maven 坐标格式或版本不符合要求。 */
    public static final String JDBC_DRIVER_COORDINATES_INVALID =
            "The Maven coordinates are invalid or unsupported.";

    /** Maven 仓库中不存在指定坐标的 artifact。 */
    public static final String JDBC_DRIVER_ARTIFACT_NOT_FOUND =
            "The Maven artifact was not found in the configured repositories.";

    /** 从 Maven 仓库解析或下载 JDBC 驱动失败。 */
    public static final String JDBC_DRIVER_RESOLVE_FAILED =
            "Failed to resolve the JDBC driver from the Maven repository.";

    /** 服务重启导致进行中的驱动安装任务中断。 */
    public static final String JDBC_DRIVER_INSTALL_INTERRUPTED =
            "The JDBC driver installation was interrupted by a service restart.";

    /** JDBC 驱动 jar 无效或未包含 java.sql.Driver 实现。 */
    public static final String JDBC_DRIVER_INVALID =
            "The JDBC driver artifact is invalid or does not contain a java.sql.Driver.";

    /** JDBC 驱动包含多个候选驱动类，需要用户选择。 */
    public static final String JDBC_DRIVER_CLASS_REQUIRED =
            "Multiple JDBC driver classes were found; select one to continue.";

    /** JDBC 驱动正被数据源引用，不能删除。 */
    public static final String JDBC_DRIVER_IN_USE =
            "The JDBC driver is still referenced by data sources.";

    /** 加载或实例化 JDBC 驱动类失败。 */
    public static final String JDBC_DRIVER_LOAD_FAILED = "Failed to load the JDBC driver class.";

    /** JDBC 驱动文件存储读写失败。 */
    public static final String JDBC_DRIVER_STORAGE_FAILED =
            "Failed to read or write JDBC driver files.";

    /** 当前部署已禁用 JDBC 驱动运行时扩展。 */
    public static final String JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED =
            "JDBC driver runtime extension is disabled in this deployment.";

    /** 逻辑关系类型非法或不受支持。 */
    public static final String INVALID_RELATION_TYPE = "Relation type is invalid.";

    /** 当前数据状态与请求操作冲突。 */
    public static final String DATA_CONFLICT =
            "The operation conflicts with the current data state.";

    /** 当前会话未解析指标口径或口径已变化。 */
    public static final String METRIC_RESOLUTION_STALE =
            "The metric definition was not resolved in this session or has changed.";

    /** 指标定义仍被其他指标引用。 */
    public static final String METRIC_DEFINITION_REFERENCED =
            "The metric definition is still referenced by other metrics.";

    /** 指标未绑定来源表。 */
    public static final String METRIC_SOURCE_MISSING = "The metric has no source table configured.";

    /** 单次检索命中的独立指标过多。 */
    public static final String METRIC_SEARCH_LIMIT_EXCEEDED =
            "A search can resolve at most 32 metrics.";

    /** 单组候选或整轮短语命中过多。 */
    public static final String METRIC_CANDIDATE_LIMIT_EXCEEDED =
            "Too many metric matches or candidates in one search.";

    /** 指标依赖超过允许的节点数。 */
    public static final String METRIC_DEPENDENCY_LIMIT_EXCEEDED =
            "Metric dependencies exceed the allowed number of nodes.";

    /** 同一数据源存在多个有效指标使用相同 key。 */
    public static final String METRIC_KEY_DUPLICATE =
            "Multiple active metrics share the same key in this datasource.";

    /** MCP 服务名称已被占用。 */
    public static final String MCP_SERVER_NAME_ALREADY_EXISTS =
            "The MCP server name already exists.";

    /** 模型配置名称已被占用。 */
    public static final String MODEL_CONFIG_NAME_ALREADY_EXISTS =
            "The model configuration name already exists.";

    /** 模型端点名称已被占用。 */
    public static final String MODEL_ENDPOINT_NAME_ALREADY_EXISTS =
            "The model endpoint name already exists.";

    /** 模型端点仍被模型配置引用。 */
    public static final String MODEL_ENDPOINT_REFERENCED =
            "The model endpoint is referenced by model configurations.";

    /** 活跃的个人访问令牌数量达到上限。 */
    public static final String USER_PAT_LIMIT_EXCEEDED =
            "The active personal access token limit has been reached.";

    /** 角色名称已被占用。 */
    public static final String ROLE_NAME_ALREADY_EXISTS = "The role name already exists.";

    /** 角色仍被用户使用。 */
    public static final String ROLE_REFERENCED_BY_USERS = "The role is still assigned to users.";

    /** 请给包含受限子查询的输出列指定别名。 */
    public static final String SQL_SUBQUERY_ALIAS_REQUIRED =
            "Specify an alias for each output expression containing a row-filtered subquery.";

    public static final String SQL_FEEDBACK_INVALID_VOTE = "SQL feedback must be UP, DOWN or NONE.";

    public static final String SQL_FEEDBACK_UNAVAILABLE =
            "The SQL execution is unavailable or cannot be uniquely identified.";

    /** 历史导出无法核验数据权限，仅超级管理员可下载，请重新查询并导出。 */
    public static final String LEGACY_EXPORT_DOWNLOAD_FORBIDDEN =
            "Only super administrators can download legacy exports. Run the query and export"
                    + " again.";

    /** 行权限字段不存在或已失效，请重新选择字段。 */
    public static final String ROW_POLICY_COLUMN_UNAVAILABLE =
            "The row filter column is missing or unavailable. Choose an available column.";

    /** 行权限仅支持文本和整数列，当前用户 ID 仅支持整数列。 */
    public static final String ROW_POLICY_TYPE_UNSUPPORTED =
            "Row filters require a text or integer column. Current user ID requires an integer"
                    + " column.";

    /** 行权限固定值为空或有重复。 */
    public static final String ROW_POLICY_VALUE_INVALID =
            "Provide non-blank, distinct row filter values and exactly one value for EQ.";

    /** 整数列的行权限固定值必须是有符号 64 位整数。 */
    public static final String ROW_POLICY_INTEGER_INVALID =
            "Fixed row filter values for integer columns must be signed 64-bit integers.";

    /** 行权限超出限制，每表最多 64 个条件，每组最多 1000 个值，每值最长 512 个字符，每表及每次查询最多 4096 个参数。 */
    public static final String ROW_POLICY_LIMIT_EXCEEDED =
            "Row filter limits exceeded. Use up to 64 conditions per table, 1000 values per set,"
                    + " 512 characters per value and 4096 parameters per table or query.";

    /** 行权限配置无效，请检查条件、字段和取值。 */
    public static final String ROW_POLICY_INVALID =
            "Invalid row policy. Check the conditions, columns and values.";

    /** 行权限缺失或已失效，请联系管理员重新配置。 */
    public static final String ROW_POLICY_UNAVAILABLE =
            "Row permissions are missing or invalid. Contact an administrator.";

    /** 无法确定当前用户的行权限身份。 */
    public static final String ROW_IDENTITY_UNAVAILABLE =
            "The current identity cannot be resolved for row permissions.";

    /** 行权限已变化，请重新查询。 */
    public static final String ROW_SCOPE_CHANGED =
            "Row permissions have changed. Run the query again.";

    /** 隐藏列和行权限必须逐表配置，并与授权表名单一致。 */
    public static final String ROLE_DATA_SCOPE_INCOMPLETE =
            "Provide hidden columns and row permissions for exactly the tables being granted.";

    /** 单独保存表名单只能保留或撤销授权，新增表请在数据范围中配置列和行权限。 */
    public static final String ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE =
            "To grant a new table, configure its column and row permissions in the data scope.";

    /** 数据范围已变更，请重新打开授权窗口。 */
    public static final String ROLE_DATA_SCOPE_CHANGED =
            "Data permissions have changed. Reopen the data scope dialog.";

    /** 角色存在启用中的邀请码，删除需要确认。 */
    public static final String ROLE_HAS_ACTIVE_INVITE_CODES =
            "The role still has active invite codes.";

    /** 相同连接字段的逻辑关系已存在。 */
    public static final String RELATION_ALREADY_EXISTS =
            "A relation with the same tables and join columns already exists.";

    /** 逻辑关系引用的表或字段元数据不可用。 */
    public static final String RELATION_METADATA_INVALID =
            "The relation references unavailable table or column metadata.";

    /** 业务域名称已被占用。 */
    public static final String DOMAIN_NAME_ALREADY_EXISTS = "The domain name already exists.";

    /** 默认业务域名称受保护，不能重命名或删除。 */
    public static final String DOMAIN_DEFAULT_PROTECTED =
            "The default domain is protected and cannot be renamed or deleted.";

    /** 业务域仍被表引用。 */
    public static final String DOMAIN_IN_USE = "The domain is still referenced by tables.";

    /** 本地账号用户名已被占用。 */
    public static final String USERNAME_ALREADY_EXISTS = "The username already exists.";

    /** 修改密码时当前密码不正确。 */
    public static final String INVALID_OLD_PASSWORD = "The current password is incorrect.";

    /** 缺少本地密码哈希的账号不支持重置密码。 */
    public static final String PASSWORD_RESET_UNSUPPORTED =
            "Password reset is not supported for external identity users.";

    /** 邀请码无效、已禁用、已过期或使用次数已耗尽。 */
    public static final String INVITE_CODE_INVALID =
            "The invite code is invalid, disabled, expired, or exhausted.";

    /** 邀请码使用次数在并发注册中被其他请求占用。 */
    public static final String INVITE_CODE_USAGE_CONFLICT =
            "The invite code is being used by another registration. Please try again.";

    /** 指标存在歧义，需用户确认选择后再操作数据。 */
    public static final String METRIC_CLARIFICATION_REQUIRED =
            "The metric selection requires clarification.";

    /** 会话绑定的数据源已不可用。 */
    public static final String BOUND_DATASOURCE_UNAVAILABLE =
            "The datasource bound to this session no longer exists.";

    /** 会话绑定的模型配置、端点或提供商已不可用。 */
    public static final String BOUND_MODEL_UNAVAILABLE =
            "The model bound to this session is unavailable.";

    /** 接口不支持请求使用的 HTTP 方法。 */
    public static final String METHOD_NOT_ALLOWED = "Request method is not supported.";

    /** 接口不支持请求的 Content-Type。 */
    public static final String UNSUPPORTED_MEDIA_TYPE = "Media type is not supported.";

    /** 请求 Accept 无法匹配可返回的媒体类型。 */
    public static final String NOT_ACCEPTABLE = "No acceptable response media type is available.";

    /** 请求、文件或结果超过大小限制。 */
    public static final String PAYLOAD_TOO_LARGE =
            "Uploaded file or request exceeds the size limit.";

    /** CSV 托管数据源或写入连接未正确配置。 */
    public static final String CSV_NOT_CONFIGURED = "CSV import is not configured correctly.";

    /** CSV 托管数据源已停用。 */
    public static final String CSV_DATASOURCE_DISABLED = "The CSV datasource is disabled.";

    /** CSV 托管数据源由管理员配置，不能修改或删除。 */
    public static final String CSV_DATASOURCE_MANAGED =
            "The CSV managed datasource is configured by the administrator and cannot be changed.";

    /** CSV 文件不符合导入要求。 */
    public static final String CSV_FILE_INVALID = "The CSV file does not meet import requirements.";

    /** CSV 字段定义或字段值与所选类型不匹配。 */
    public static final String CSV_SCHEMA_INVALID =
            "The CSV column definition or value is invalid.";

    /** CSV 导入任务不存在或已删除。 */
    public static final String CSV_TASK_NOT_FOUND = "CSV import task not found.";

    /** CSV 任务状态已被并发请求改变。 */
    public static final String CSV_TASK_STATE_CONFLICT =
            "The CSV task state was changed by another request.";

    /** CSV 任务当前状态不允许该操作。 */
    public static final String CSV_TASK_OPERATION_NOT_ALLOWED =
            "The CSV task state does not allow this operation.";

    /** CSV 任务不属于当前数据源。 */
    public static final String CSV_TASK_DATASOURCE_MISMATCH =
            "The CSV task does not belong to this datasource.";

    /** CSV 表尚未就绪或不属于当前数据源。 */
    public static final String CSV_TABLE_NOT_READY =
            "The CSV table is not ready or does not belong to this datasource.";

    /** CSV 表不属于当前数据源。 */
    public static final String CSV_TABLE_DATASOURCE_MISMATCH =
            "The CSV table does not belong to this datasource.";

    /** CSV 表仍被指标或逻辑关系引用。 */
    public static final String CSV_TABLE_REFERENCED =
            "The CSV table is still referenced and cannot be deleted.";

    /** CSV 物理表、上传文件或语义数据清理失败。 */
    public static final String CSV_DELETE_FAILED = "Failed to delete the CSV import.";

    /** 数据源连接或数据库元数据读取失败。 */
    public static final String SCHEMA_READ_FAILED = "Failed to read the database schema.";

    /** 模型提供商不受支持。 */
    public static final String UNSUPPORTED_MODEL_PROVIDER = "The model provider is not supported.";

    /** 模型提供商配置缺失或服务不可用。 */
    public static final String MODEL_PROVIDER_UNAVAILABLE = "Model provider is unavailable.";

    /** 模型端点已禁用。 */
    public static final String MODEL_ENDPOINT_DISABLED = "The model endpoint is disabled.";

    /** 模型服务拒绝后端凭证，与用户登录状态无关。 */
    public static final String MODEL_AUTHENTICATION_FAILED = "Model authentication failed.";

    /** 当前用户没有可用模型配置，或会话绑定的模型配置已不可用。 */
    public static final String MODEL_NOT_CONFIGURED =
            "No available model is configured for this session.";

    /** 数据服务暂时不可用。 */
    public static final String DATA_SERVICE_UNAVAILABLE =
            "The data service is temporarily unavailable.";

    /** 业务操作失败，且没有更具体的服务端错误码。 */
    public static final String OPERATION_FAILED = "Operation failed.";

    /** SQL 执行失败。 */
    public static final String SQL_EXECUTION_FAILED = "SQL execution failed.";

    /** 数据访问失败。 */
    public static final String DATA_ACCESS_FAILED = "Data access failed.";

    /** 未识别的服务端异常。 */
    public static final String INTERNAL_ERROR = "Internal server error.";

    /** 登录失败次数或频率超过限制。 */
    public static final String LOGIN_RATE_LIMITED =
            "Too many failed login attempts. Please try again later.";

    /** 登录用户名或密码不正确。 */
    public static final String INVALID_CREDENTIALS = "Invalid username or password.";

    /** 登录账号已被禁用。 */
    public static final String ACCOUNT_DISABLED = "The account is disabled.";

    /** 账号必须先修改密码才能继续操作。 */
    public static final String PASSWORD_CHANGE_REQUIRED =
            "You must change your password before continuing.";

    /** 系统已经完成初始化。 */
    public static final String SYSTEM_ALREADY_INITIALIZED =
            "The system has already been initialized.";

    /** 第三方登录平台不可用。 */
    public static final String THIRD_PARTY_PROVIDER_NOT_FOUND =
            "The third-party login provider is not available.";

    /** 第三方登录平台标识已存在。 */
    public static final String THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS =
            "The third-party provider code already exists.";

    /** 第三方登录平台标识不可修改。 */
    public static final String THIRD_PARTY_PROVIDER_CODE_IMMUTABLE =
            "The third-party provider code cannot be changed.";

    /** 第三方登录平台仍被绑定。 */
    public static final String THIRD_PARTY_PROVIDER_IN_USE =
            "The third-party provider is still bound by users and cannot be deleted.";

    /** 第三方登录平台配置无效。 */
    public static final String THIRD_PARTY_PROVIDER_CONFIG_INVALID =
            "The third-party provider configuration is invalid.";

    /** 第三方客户端密钥无法读取。 */
    public static final String THIRD_PARTY_CLIENT_SECRET_INVALID =
            "The saved third-party client secret cannot be read.";

    /** 第三方授权状态无效。 */
    public static final String THIRD_PARTY_AUTH_STATE_INVALID =
            "The third-party authorization state is invalid or expired.";

    /** 第三方平台认证失败。 */
    public static final String THIRD_PARTY_AUTH_FAILED = "Third-party authentication failed.";

    /** 第三方平台应用权限不足。 */
    public static final String THIRD_PARTY_AUTH_PERMISSION_DENIED =
            "The third-party provider app lacks the required permissions.";

    /** 服务器出口 IP 不在第三方平台可信 IP 白名单中。 */
    public static final String THIRD_PARTY_AUTH_IP_NOT_ALLOWED =
            "The server outbound IP is not in the third-party provider trusted IP allowlist.";

    /** 第三方平台客户端配置无效。 */
    public static final String THIRD_PARTY_AUTH_CLIENT_INVALID =
            "The third-party provider client configuration is invalid.";

    /** 第三方授权码无效或已过期。 */
    public static final String THIRD_PARTY_AUTH_CODE_INVALID =
            "The third-party authorization code is invalid or expired.";

    /** 第三方平台授权范围配置无效。 */
    public static final String THIRD_PARTY_AUTH_SCOPE_INVALID =
            "The third-party provider scope configuration is invalid.";

    /** 第三方平台授权请求无效。 */
    public static final String THIRD_PARTY_AUTH_REQUEST_INVALID =
            "The third-party authorization request is invalid.";

    /** 用户取消第三方授权。 */
    public static final String THIRD_PARTY_AUTH_DENIED = "Third-party authorization was denied.";

    /** 第三方账号未绑定本地账号。 */
    public static final String THIRD_PARTY_ACCOUNT_NOT_BOUND =
            "The third-party account is not bound to a local account.";

    /** 第三方身份已绑定到其他本地账号。 */
    public static final String THIRD_PARTY_IDENTITY_ALREADY_BOUND =
            "The third-party account is already bound to another local account.";

    /** 当前账号已绑定该平台。 */
    public static final String THIRD_PARTY_PROVIDER_ALREADY_BOUND =
            "The current account already has a binding for this provider.";

    /** 登录交换码无效。 */
    public static final String THIRD_PARTY_EXCHANGE_CODE_INVALID =
            "The third-party login exchange code is invalid or expired.";

    /** 账号已禁用本地密码登录。 */
    public static final String LOCAL_LOGIN_DISABLED =
            "Local password sign-in is disabled for this account. Use a third-party account to sign"
                    + " in.";

    /** 至少需要保留一种可用登录方式。 */
    public static final String LOCAL_LOGIN_LAST_METHOD_REQUIRED =
            "At least one usable sign-in method must remain.";

    /** 仍有用户仅依赖该第三方平台登录。 */
    public static final String THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN =
            "Some users can only sign in with this provider and cannot have it disabled.";

    /** 请求频率超过限制。 */
    public static final String REQUEST_RATE_LIMITED = "Too many requests. Please try again later.";

    /** 结果快照过期、文件缺失或历史引用失效。 */
    public static final String RESULT_UNAVAILABLE = "Result has expired or is unavailable.";

    /** 结果快照超过配置的行数或文件大小限制。 */
    public static final String RESULT_LIMIT_EXCEEDED =
            "Result exceeds configured row or file size limits.";

    /** 工具未注册；message 的 %s 为请求的工具名。 */
    public static final String TOOL_NOT_FOUND = "Tool not found: %s";

    /** 缺少工具必填参数；message 与 hint 的 %s 均为字段名。 */
    public static final String TOOL_PARAMETER_MISSING = "Missing parameter: %s";

    /** 工具参数类型不匹配；message 与 hint 的 %s 均为字段名。 */
    public static final String TOOL_PARAMETER_INVALID = "Invalid parameter type: %s";

    /** SDK 工具参数校验失败；依次填入工具名和 SDK 返回的具体原因。 */
    public static final String TOOL_SCHEMA_INVALID = "Invalid parameters for tool '%s': %s";

    /** 当前工具既未指定数据源，也无法从会话范围推导唯一的数据源。 */
    public static final String TOOL_DATASOURCE_REQUIRED =
            "A datasource must be selected for this tool call.";

    /** SQL 连接校验拒绝执行时的统一前缀；占位符保留具体校验原因。 */
    public static final String SQL_VALIDATION_BLOCKED = "SQL validation blocked: %s";

    /** 当前兼容范围不允许 CTE。 */
    public static final String SQL_CTE_UNSUPPORTED = "CTEs are unsupported.";

    /** 查询结构不属于支持的 SELECT 形式。 */
    public static final String SQL_QUERY_STRUCTURE_UNSUPPORTED = "Unsupported query structure.";

    /** JOIN 中重复使用同一表或别名，不能证明主表行粒度不变。 */
    public static final String SQL_JOIN_REPEATED_SOURCE = "Repeated table or alias in JOIN.";

    /** 缺少完整匹配连接键的已启用关系；占位符为目标表名。 */
    public static final String SQL_JOIN_RELATION_NOT_APPROVED =
            "JOIN to %s has no enabled many-to-one/one-to-one relation matching all keys.";

    /** JOIN 类型或修饰符不在允许范围内。 */
    public static final String SQL_JOIN_TYPE_UNSUPPORTED = "Unsupported JOIN type.";

    /** 连接条件不能证明 JOIN 保持主表行粒度。 */
    public static final String SQL_JOIN_ROW_PRESERVATION_UNPROVEN =
            "JOIN condition cannot prove row preservation.";

    /** JOIN 来源不是当前 schema 内的直接物理表引用。 */
    public static final String SQL_JOIN_SOURCE_UNSUPPORTED = "Unsupported JOIN source.";

    /** 当前部署已关闭二次验证机制。 */
    public static final String SECOND_FACTOR_DISABLED =
            "Second-factor authentication is disabled for this deployment.";

    /** 当前操作需要先通过二次验证。 */
    public static final String SECOND_FACTOR_REQUIRED =
            "A second-factor verification is required before this operation.";

    /** 策略要求二次验证但尚未绑定因子。 */
    public static final String SECOND_FACTOR_SETUP_REQUIRED =
            "Second-factor authentication must be configured before this operation.";

    /** TOTP 验证码无效或已使用。 */
    public static final String SECOND_FACTOR_CODE_INVALID =
            "The verification code is invalid, expired, or already used.";

    /** TOTP 密钥解密失败。 */
    public static final String SECOND_FACTOR_SECRET_INVALID =
            "The stored TOTP secret cannot be read.";

    /** TOTP 已启用。 */
    public static final String SECOND_FACTOR_ALREADY_ENABLED =
            "TOTP is already enabled for this account.";

    /** 角色强制要求二次验证。 */
    public static final String SECOND_FACTOR_REQUIRED_BY_ROLE =
            "The current role requires second-factor authentication.";

    /** 至少需要保留一种验证因子。 */
    public static final String SECOND_FACTOR_LAST_FACTOR_REQUIRED =
            "At least one second factor must remain enabled.";

    /** 恢复码无效。 */
    public static final String RECOVERY_CODE_INVALID =
            "The recovery code is invalid or has already been used.";

    /** 尚未生成恢复码。 */
    public static final String RECOVERY_CODES_NOT_GENERATED =
            "Recovery codes have not been generated for this account.";

    /** Passkey 未启用。 */
    public static final String PASSKEY_DISABLED = "Passkey authentication is not enabled.";

    /** Passkey 配置无效。 */
    public static final String PASSKEY_CONFIG_INVALID =
            "Passkey configuration is invalid on the server.";

    /** Passkey 挑战无效。 */
    public static final String PASSKEY_CHALLENGE_INVALID =
            "The Passkey challenge is invalid or expired.";

    /** Passkey 验证失败。 */
    public static final String PASSKEY_VERIFICATION_FAILED =
            "The Passkey registration or assertion could not be verified.";

    /** Passkey 凭证不存在。 */
    public static final String PASSKEY_CREDENTIAL_NOT_FOUND =
            "The Passkey credential does not exist or belongs to another user.";

    /** Passkey 凭证数量过多。 */
    public static final String PASSKEY_CREDENTIAL_LIMIT_EXCEEDED =
            "The maximum number of Passkey credentials has been reached.";

    /** 无可用交互通道。 */
    public static final String SECOND_FACTOR_INTERACTIVE_UNAVAILABLE =
            "No interactive channel is available to complete second-factor verification.";

    /** 验证会话无效。 */
    public static final String SECOND_FACTOR_VERIFICATION_SESSION_INVALID =
            "The second-factor verification session is invalid, expired, or already consumed.";
}
