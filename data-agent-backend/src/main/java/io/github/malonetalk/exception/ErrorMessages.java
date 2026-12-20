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

    /** 当前没有可用的启用数据源。 */
    public static final String NO_ACTIVE_DATASOURCE = "No active datasource is available.";

    /** 数据源类型不在支持范围内。 */
    public static final String UNSUPPORTED_DATASOURCE_TYPE = "Datasource type is not supported.";

    /** 后端未安装对应数据库的 JDBC 驱动。 */
    public static final String JDBC_DRIVER_NOT_FOUND =
            "The JDBC driver for this database is not bundled in the backend.";

    /** 逻辑关系类型非法或不受支持。 */
    public static final String INVALID_RELATION_TYPE = "Relation type is invalid.";

    /** 当前数据状态与请求操作冲突。 */
    public static final String DATA_CONFLICT =
            "The operation conflicts with the current data state.";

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

    /** CSV 文件不符合导入要求。 */
    public static final String CSV_FILE_INVALID = "The CSV file does not meet import requirements.";

    /** CSV 字段定义或字段值与所选类型不匹配。 */
    public static final String CSV_SCHEMA_INVALID =
            "The CSV column definition or value is invalid.";

    /** CSV 导入任务不存在或已删除。 */
    public static final String CSV_TASK_NOT_FOUND = "CSV import task not found.";

    /** CSV 任务状态不允许操作，或已被并发请求改变。 */
    public static final String CSV_TASK_STATE_CONFLICT =
            "The CSV task state does not allow this operation.";

    /** CSV 表尚未就绪或不属于当前数据源。 */
    public static final String CSV_TABLE_NOT_READY =
            "The CSV table is not ready or does not belong to this datasource.";

    /** CSV 表仍被指标或逻辑关系引用。 */
    public static final String CSV_TABLE_REFERENCED =
            "The CSV table is still referenced and cannot be deleted.";

    /** CSV 物理表、上传文件或语义数据清理失败。 */
    public static final String CSV_DELETE_FAILED = "Failed to delete the CSV import.";

    /** 数据源连接或数据库元数据读取失败。 */
    public static final String SCHEMA_READ_FAILED = "Failed to read the database schema.";

    /** 模型提供商配置缺失或服务不可用。 */
    public static final String MODEL_PROVIDER_UNAVAILABLE = "Model provider is unavailable.";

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
}
