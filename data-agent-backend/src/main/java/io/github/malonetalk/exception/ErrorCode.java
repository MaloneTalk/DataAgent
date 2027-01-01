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

/** 稳定的业务错误标识；名称直接用于响应和历史记录，状态、文案及建议由 ErrorType 组合。 */
public enum ErrorCode {
    /** 请求参数格式或取值非法，且没有更具体的业务错误码。 */
    BAD_REQUEST,

    /** 缺少有效凭证或当前用户不可用。 */
    UNAUTHORIZED,

    /** 字段或方法参数未通过校验。 */
    VALIDATION_FAILED,

    /** SQL 未通过安全检查。 */
    SQL_NOT_ALLOWED,

    /** 请求的资源不存在或不可访问。 */
    RESOURCE_NOT_FOUND,

    /** 当前身份没有访问资源或执行操作的权限。 */
    FORBIDDEN,

    /** 请求被取消，不代表应自动启动下一次执行。 */
    REQUEST_CANCELLED,

    /** 请求执行超过允许时限。 */
    REQUEST_TIMEOUT,

    /** 数据库查询执行超时。 */
    QUERY_TIMEOUT,

    /** Python 代码、输入或子进程执行失败。 */
    PYTHON_EXECUTION_FAILED,

    /** Python 并发许可已用尽，本次计算尚未开始。 */
    PYTHON_CAPACITY_EXCEEDED,

    /** Python 分析执行超时。 */
    PYTHON_TIMEOUT,

    /** Python 分析被取消。 */
    PYTHON_CANCELLED,

    /** Python 分析代码、输入或输出不符合要求。 */
    PYTHON_ANALYSIS_FAILED,

    /** Python 分析结果超过行数或列数限制。 */
    PYTHON_RESULT_LIMIT,

    /** Python 分析并发许可已用尽。 */
    PYTHON_BUSY,

    /** SQL 语法非法或不在支持范围内。 */
    SQL_SYNTAX_UNSUPPORTED,

    /** 应用数据库结构落后于当前服务版本，需要执行迁移。 */
    SCHEMA_UPGRADE_REQUIRED,

    /** 客户端 User-Agent 版本缺失或格式非法。 */
    CLIENT_VERSION_INVALID,

    /** 客户端版本低于服务端最低要求。 */
    CLIENT_VERSION_UNSUPPORTED,

    /** 取消已请求，但数据库任务终止尚未确认。 */
    SQL_TERMINATION_UNCONFIRMED,

    /** 模型请求执行失败。 */
    MODEL_EXECUTION_FAILED,

    /** 语义表已隐藏，不能参与当前查询。 */
    TABLE_HIDDEN,

    /** 表尚未从数据源同步。 */
    TABLE_NOT_SYNCHRONIZED,

    /** 字段尚未同步或不存在。 */
    COLUMN_NOT_SYNCHRONIZED,

    /** 当前没有可用的启用数据源。 */
    NO_ACTIVE_DATASOURCE,

    /** 数据源类型不在支持范围内。 */
    UNSUPPORTED_DATASOURCE_TYPE,

    /** 数据源连接验证失败。 */
    DATASOURCE_CONNECTION_FAILED,

    /** 已保存的数据源密码无法读取。 */
    DATASOURCE_PASSWORD_INVALID,

    /** 已保存的 JDBC URL 无法读取。 */
    DATASOURCE_URL_INVALID,

    /** 已保存的模型 API Key 无法读取。 */
    MODEL_API_KEY_INVALID,

    /** 后端未安装对应数据库的 JDBC 驱动。 */
    JDBC_DRIVER_NOT_FOUND,

    /** Maven 坐标格式或版本不符合要求。 */
    JDBC_DRIVER_COORDINATES_INVALID,

    /** Maven 仓库中不存在指定坐标的 artifact。 */
    JDBC_DRIVER_ARTIFACT_NOT_FOUND,

    /** 从 Maven 仓库解析或下载 JDBC 驱动失败。 */
    JDBC_DRIVER_RESOLVE_FAILED,

    /** 服务重启导致进行中的驱动安装任务中断。 */
    JDBC_DRIVER_INSTALL_INTERRUPTED,

    /** JDBC 驱动 jar 无效或未包含 java.sql.Driver 实现。 */
    JDBC_DRIVER_INVALID,

    /** JDBC 驱动包含多个候选驱动类，需要用户选择。 */
    JDBC_DRIVER_CLASS_REQUIRED,

    /** JDBC 驱动正被数据源引用，不能删除。 */
    JDBC_DRIVER_IN_USE,

    /** 加载或实例化 JDBC 驱动类失败。 */
    JDBC_DRIVER_LOAD_FAILED,

    /** JDBC 驱动文件存储读写失败。 */
    JDBC_DRIVER_STORAGE_FAILED,

    /** 当前部署已禁用 JDBC 驱动运行时扩展。 */
    JDBC_DRIVER_RUNTIME_EXTENSION_DISABLED,

    /** 逻辑关系类型非法或不受支持。 */
    INVALID_RELATION_TYPE,

    /** 当前数据状态与请求操作冲突。 */
    DATA_CONFLICT,

    /** 指标已存在但还未绑定来源表。 */
    METRIC_SOURCE_MISSING,

    /** 同一数据源存在多个有效指标使用相同 key。 */
    METRIC_KEY_DUPLICATE,

    /** 当前会话未解析指标口径或口径已变化。 */
    METRIC_RESOLUTION_STALE,

    /** 指标定义仍被其他指标引用。 */
    METRIC_DEFINITION_REFERENCED,

    /** 单次检索命中的独立指标过多。 */
    METRIC_SEARCH_LIMIT_EXCEEDED,

    /** 单组或整轮可读候选过多，须缩小检索范围。 */
    METRIC_CANDIDATE_LIMIT_EXCEEDED,

    /** 指标依赖超过允许的节点数。 */
    METRIC_DEPENDENCY_LIMIT_EXCEEDED,

    /** MCP 服务名称已被占用。 */
    MCP_SERVER_NAME_ALREADY_EXISTS,

    /** 模型配置名称已被占用。 */
    MODEL_CONFIG_NAME_ALREADY_EXISTS,

    /** 模型端点名称已被占用。 */
    MODEL_ENDPOINT_NAME_ALREADY_EXISTS,

    /** 模型端点仍被模型配置引用。 */
    MODEL_ENDPOINT_REFERENCED,

    /** 活跃的个人访问令牌数量达到上限。 */
    USER_PAT_LIMIT_EXCEEDED,

    /** 角色名称已被占用。 */
    ROLE_NAME_ALREADY_EXISTS,

    /** 角色仍被用户使用。 */
    ROLE_REFERENCED_BY_USERS,

    /** 请给包含受限子查询的输出列指定别名。 */
    SQL_SUBQUERY_ALIAS_REQUIRED,

    /** SQL 反馈值无效。 */
    SQL_FEEDBACK_INVALID_VOTE,

    /** 无法唯一定位一条可见且成功的 SQL 执行记录。 */
    SQL_FEEDBACK_UNAVAILABLE,

    /** 历史导出无法核验数据权限，仅超级管理员可下载，请重新查询并导出。 */
    LEGACY_EXPORT_DOWNLOAD_FORBIDDEN,

    /** 行权限字段不存在或已失效，请重新选择字段。 */
    ROW_POLICY_COLUMN_UNAVAILABLE,

    /** 行权限仅支持文本和整数列，当前用户 ID 仅支持整数列。 */
    ROW_POLICY_TYPE_UNSUPPORTED,

    /** 行权限固定值为空或有重复。 */
    ROW_POLICY_VALUE_INVALID,

    /** 整数列的行权限固定值必须是有符号 64 位整数。 */
    ROW_POLICY_INTEGER_INVALID,

    /** 行权限超出限制，每表最多 64 个条件，每组最多 1000 个值，每值最长 512 个字符，每表及每次查询最多 4096 个参数。 */
    ROW_POLICY_LIMIT_EXCEEDED,

    /** 行权限配置无效，请检查条件、字段和取值。 */
    ROW_POLICY_INVALID,

    /** 行权限缺失或已失效，请联系管理员重新配置。 */
    ROW_POLICY_UNAVAILABLE,

    /** 无法确定当前用户的行权限身份。 */
    ROW_IDENTITY_UNAVAILABLE,

    /** 行权限已变化，请重新查询。 */
    ROW_SCOPE_CHANGED,

    /** 隐藏列和行权限必须逐表配置，并与授权表名单一致。 */
    ROLE_DATA_SCOPE_INCOMPLETE,

    /** 单独保存表名单只能保留或撤销授权，新增表请在数据范围中配置列和行权限。 */
    ROLE_TABLE_GRANT_REQUIRES_DATA_SCOPE,

    /** 数据范围已变更，请重新打开授权窗口。 */
    ROLE_DATA_SCOPE_CHANGED,

    /** 角色存在启用中的邀请码，删除需要确认。 */
    ROLE_HAS_ACTIVE_INVITE_CODES,

    /** 相同连接字段的逻辑关系已存在。 */
    RELATION_ALREADY_EXISTS,

    /** 逻辑关系引用的表或字段元数据不可用。 */
    RELATION_METADATA_INVALID,

    /** 业务域名称已被占用。 */
    DOMAIN_NAME_ALREADY_EXISTS,

    /** 默认业务域名称受保护，不能重命名或删除。 */
    DOMAIN_DEFAULT_PROTECTED,

    /** 业务域仍被表引用。 */
    DOMAIN_IN_USE,

    /** 本地账号用户名已被占用。 */
    USERNAME_ALREADY_EXISTS,

    /** 修改密码时当前密码不正确。 */
    INVALID_OLD_PASSWORD,

    /** 缺少本地密码哈希的账号不支持重置密码。 */
    PASSWORD_RESET_UNSUPPORTED,

    /** 邀请码无效、已禁用、已过期或使用次数已耗尽。 */
    INVITE_CODE_INVALID,

    /** 邀请码使用次数在并发注册中被其他请求占用。 */
    INVITE_CODE_USAGE_CONFLICT,

    /** 指标存在歧义，需用户确认选择后再操作数据。 */
    METRIC_CLARIFICATION_REQUIRED,

    /** 会话绑定的数据源已不可用。 */
    BOUND_DATASOURCE_UNAVAILABLE,

    /** 会话绑定的模型配置、端点或提供商已不可用。 */
    BOUND_MODEL_UNAVAILABLE,

    /** 接口不支持请求使用的 HTTP 方法。 */
    METHOD_NOT_ALLOWED,

    /** 接口不支持请求的 Content-Type。 */
    UNSUPPORTED_MEDIA_TYPE,

    /** 请求 Accept 无法匹配可返回的媒体类型。 */
    NOT_ACCEPTABLE,

    /** 请求、文件或结果超过大小限制。 */
    PAYLOAD_TOO_LARGE,

    /** 结果快照不可用或已失效。 */
    RESULT_UNAVAILABLE,

    /** 结果快照超过配置的行数或文件大小限制。 */
    RESULT_LIMIT_EXCEEDED,

    /** 工具未注册。 */
    TOOL_NOT_FOUND,

    /** 缺少工具必填参数。 */
    TOOL_PARAMETER_MISSING,

    /** 工具参数类型不匹配。 */
    TOOL_PARAMETER_INVALID,

    /** CSV 托管数据源或写入连接未正确配置。 */
    CSV_NOT_CONFIGURED,

    /** CSV 托管数据源已停用。 */
    CSV_DATASOURCE_DISABLED,

    /** CSV 托管数据源由管理员配置，不能修改或删除。 */
    CSV_DATASOURCE_MANAGED,

    /** CSV 文件不符合导入要求。 */
    CSV_FILE_INVALID,

    /** CSV 字段定义或字段值与所选类型不匹配。 */
    CSV_SCHEMA_INVALID,

    /** CSV 导入任务不存在或已删除。 */
    CSV_TASK_NOT_FOUND,

    /** CSV 任务状态已被并发请求改变。 */
    CSV_TASK_STATE_CONFLICT,

    /** CSV 任务当前状态不允许该操作。 */
    CSV_TASK_OPERATION_NOT_ALLOWED,

    /** CSV 任务不属于当前数据源。 */
    CSV_TASK_DATASOURCE_MISMATCH,

    /** CSV 表尚未就绪或不属于当前数据源。 */
    CSV_TABLE_NOT_READY,

    /** CSV 表不属于当前数据源。 */
    CSV_TABLE_DATASOURCE_MISMATCH,

    /** CSV 表仍被指标或逻辑关系引用。 */
    CSV_TABLE_REFERENCED,

    /** CSV 物理表、上传文件或语义数据清理失败。 */
    CSV_DELETE_FAILED,

    /** 数据源连接或数据库元数据读取失败。 */
    SCHEMA_READ_FAILED,

    /** 模型提供商不受支持。 */
    UNSUPPORTED_MODEL_PROVIDER,

    /** 模型提供商配置缺失或服务不可用。 */
    MODEL_PROVIDER_UNAVAILABLE,

    /** 模型端点已禁用。 */
    MODEL_ENDPOINT_DISABLED,

    /** 模型服务拒绝后端凭证，与用户登录状态无关。 */
    MODEL_AUTHENTICATION_FAILED,

    /** 当前用户没有可用模型配置，或会话绑定的模型配置已不可用。 */
    MODEL_NOT_CONFIGURED,

    /** 数据服务暂时不可用。 */
    DATA_SERVICE_UNAVAILABLE,

    /** 业务操作失败，且没有更具体的服务端错误码。 */
    OPERATION_FAILED,

    /** SQL 执行失败。 */
    SQL_EXECUTION_FAILED,

    /** 数据访问失败。 */
    DATA_ACCESS_FAILED,

    /** 未识别的服务端异常。 */
    INTERNAL_ERROR,

    /** 登录失败次数或频率超过限制，需要等待后重试。 */
    LOGIN_RATE_LIMITED,

    /** 登录用户名或密码不正确。 */
    INVALID_CREDENTIALS,

    /** 登录账号已被禁用。 */
    ACCOUNT_DISABLED,

    /** 账号必须先修改密码才能继续访问受保护接口。 */
    PASSWORD_CHANGE_REQUIRED,

    /** 账号已禁用本地密码登录，需要使用第三方账号登录。 */
    LOCAL_LOGIN_DISABLED,

    /** 操作会导致用户没有任何可用的登录方式。 */
    LOCAL_LOGIN_LAST_METHOD_REQUIRED,

    /** 仍有用户仅依赖该第三方平台登录，不能停用平台。 */
    THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN,

    /** 系统已完成首次初始化，不能再次创建初始超级管理员。 */
    SYSTEM_ALREADY_INITIALIZED,

    /** 第三方登录平台不存在或未启用。 */
    THIRD_PARTY_PROVIDER_NOT_FOUND,

    /** 第三方登录平台标识已被占用。 */
    THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS,

    /** 第三方登录平台标识创建后不可修改。 */
    THIRD_PARTY_PROVIDER_CODE_IMMUTABLE,

    /** 第三方登录平台仍被用户绑定，不能删除。 */
    THIRD_PARTY_PROVIDER_IN_USE,

    /** 第三方登录平台配置不完整或格式无效。 */
    THIRD_PARTY_PROVIDER_CONFIG_INVALID,

    /** 已保存的第三方客户端密钥无法解密。 */
    THIRD_PARTY_CLIENT_SECRET_INVALID,

    /** 第三方授权 state 无效、已过期或已使用。 */
    THIRD_PARTY_AUTH_STATE_INVALID,

    /** 第三方平台授权或用户信息请求失败。 */
    THIRD_PARTY_AUTH_FAILED,

    /** 第三方平台应用缺少接口或数据权限。 */
    THIRD_PARTY_AUTH_PERMISSION_DENIED,

    /** 服务器出口 IP 不在第三方平台可信 IP 白名单中。 */
    THIRD_PARTY_AUTH_IP_NOT_ALLOWED,

    /** 第三方平台客户端凭证或回调地址配置无效。 */
    THIRD_PARTY_AUTH_CLIENT_INVALID,

    /** 第三方授权码无效、已过期或已使用。 */
    THIRD_PARTY_AUTH_CODE_INVALID,

    /** 第三方平台授权范围配置无效。 */
    THIRD_PARTY_AUTH_SCOPE_INVALID,

    /** 第三方平台授权请求参数或配置无效。 */
    THIRD_PARTY_AUTH_REQUEST_INVALID,

    /** 用户在第三方平台取消了授权。 */
    THIRD_PARTY_AUTH_DENIED,

    /** 第三方账号尚未绑定本地账号。 */
    THIRD_PARTY_ACCOUNT_NOT_BOUND,

    /** 该第三方身份已绑定到其他本地账号。 */
    THIRD_PARTY_IDENTITY_ALREADY_BOUND,

    /** 当前本地账号已绑定该平台，需要先解绑再绑定其他身份。 */
    THIRD_PARTY_PROVIDER_ALREADY_BOUND,

    /** 一次性登录交换码无效、已过期或已使用。 */
    THIRD_PARTY_EXCHANGE_CODE_INVALID,

    /** 请求频率超过当前限流策略。 */
    REQUEST_RATE_LIMITED,

    /** 当前操作需要先通过二次验证。 */
    SECOND_FACTOR_REQUIRED,

    /** 当前部署已关闭二次验证机制。 */
    SECOND_FACTOR_DISABLED,

    /** 当前策略要求二次验证，但用户尚未绑定任何验证因子。 */
    SECOND_FACTOR_SETUP_REQUIRED,

    /** TOTP 验证码不正确、已过期或已使用。 */
    SECOND_FACTOR_CODE_INVALID,

    /** 已保存的 TOTP 密钥无法解密。 */
    SECOND_FACTOR_SECRET_INVALID,

    /** 当前账号已启用 TOTP，不能重复开始绑定。 */
    SECOND_FACTOR_ALREADY_ENABLED,

    /** 当前角色强制要求二次验证，不能关闭个人开关。 */
    SECOND_FACTOR_REQUIRED_BY_ROLE,

    /** 当前策略要求保留至少一种验证因子。 */
    SECOND_FACTOR_LAST_FACTOR_REQUIRED,

    /** 恢复码无效或已使用。 */
    RECOVERY_CODE_INVALID,

    /** 当前账号尚未生成恢复码。 */
    RECOVERY_CODES_NOT_GENERATED,

    /** 当前部署未启用 Passkey。 */
    PASSKEY_DISABLED,

    /** Passkey 配置无效，无法执行验证。 */
    PASSKEY_CONFIG_INVALID,

    /** Passkey 挑战 token 无效或已过期。 */
    PASSKEY_CHALLENGE_INVALID,

    /** Passkey 注册或断言验证失败。 */
    PASSKEY_VERIFICATION_FAILED,

    /** Passkey 凭证不存在或不属于当前用户。 */
    PASSKEY_CREDENTIAL_NOT_FOUND,

    /** Passkey 凭证数量超过上限。 */
    PASSKEY_CREDENTIAL_LIMIT_EXCEEDED,

    /** 当前环境没有可用的二次验证交互通道。 */
    SECOND_FACTOR_INTERACTIVE_UNAVAILABLE,

    /** CLI 浏览器验证会话无效或已过期。 */
    SECOND_FACTOR_VERIFICATION_SESSION_INVALID;

    /** 返回既有对外业务码；枚举名称属于兼容契约，不应随展示文案改名。 */
    public String getCode() {
        return name();
    }
}
