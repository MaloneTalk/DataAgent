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

    /** 当前没有可用的启用数据源。 */
    NO_ACTIVE_DATASOURCE,

    /** 数据源类型不在支持范围内。 */
    UNSUPPORTED_DATASOURCE_TYPE,

    /** 后端未安装对应数据库的 JDBC 驱动。 */
    JDBC_DRIVER_NOT_FOUND,

    /** 逻辑关系类型非法或不受支持。 */
    INVALID_RELATION_TYPE,

    /** 当前数据状态与请求操作冲突。 */
    DATA_CONFLICT,

    /** 同一数据源存在多个有效指标使用相同 key。 */
    METRIC_KEY_DUPLICATE,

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

    /** 邀请码无效、已禁用、已过期或使用次数已耗尽。 */
    INVITE_CODE_INVALID,

    /** 邀请码使用次数在并发注册中被其他请求占用。 */
    INVITE_CODE_USAGE_CONFLICT,

    /** 指标存在歧义，需用户确认选择后再操作数据。 */
    METRIC_CLARIFICATION_REQUIRED,

    /** 会话绑定的数据源已不可用。 */
    BOUND_DATASOURCE_UNAVAILABLE,

    /** 接口不支持请求使用的 HTTP 方法。 */
    METHOD_NOT_ALLOWED,

    /** 接口不支持请求的 Content-Type。 */
    UNSUPPORTED_MEDIA_TYPE,

    /** 请求 Accept 无法匹配可返回的媒体类型。 */
    NOT_ACCEPTABLE,

    /** 请求、文件或结果超过大小限制。 */
    PAYLOAD_TOO_LARGE,

    /** CSV 托管数据源或写入连接未正确配置。 */
    CSV_NOT_CONFIGURED,

    /** CSV 托管数据源已停用。 */
    CSV_DATASOURCE_DISABLED,

    /** CSV 文件不符合导入要求。 */
    CSV_FILE_INVALID,

    /** CSV 字段定义或字段值与所选类型不匹配。 */
    CSV_SCHEMA_INVALID,

    /** CSV 导入任务不存在或已删除。 */
    CSV_TASK_NOT_FOUND,

    /** CSV 任务状态不允许操作，或已被并发请求改变。 */
    CSV_TASK_STATE_CONFLICT,

    /** CSV 表尚未就绪或不属于当前数据源。 */
    CSV_TABLE_NOT_READY,

    /** CSV 表仍被指标或逻辑关系引用。 */
    CSV_TABLE_REFERENCED,

    /** CSV 物理表、上传文件或语义数据清理失败。 */
    CSV_DELETE_FAILED,

    /** 数据源连接或数据库元数据读取失败。 */
    SCHEMA_READ_FAILED,

    /** 模型提供商配置缺失或服务不可用。 */
    MODEL_PROVIDER_UNAVAILABLE,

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
    INTERNAL_ERROR;

    /** 返回既有对外业务码；枚举名称属于兼容契约，不应随展示文案改名。 */
    public String getCode() {
        return name();
    }
}
