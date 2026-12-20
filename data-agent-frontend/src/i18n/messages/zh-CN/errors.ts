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
  requestFailed: '请求失败',
  networkError: '网络错误',
  sessionExpired: '登录已过期，请重新登录',
  loadFailed: '加载失败',
  streamInterrupted: '响应意外中断，任务结果未确认，请稍后重试。',
  schemaUpgradeTitle: '数据库需要升级',
  schemaUpgradeConfirm: '知道了',
  schemaUpgradeContent: '服务端数据库结构已过期，请先完成数据库升级。',
  codes: {
    BAD_REQUEST: '请求参数有误',
    UNAUTHORIZED: '登录已过期或未登录，请重新登录',
    VALIDATION_FAILED: '提交的数据未通过校验',
    SQL_NOT_ALLOWED: 'SQL 未通过安全检查',
    RESOURCE_NOT_FOUND: '请求的资源不存在或不可访问',
    FORBIDDEN: '没有访问该资源的权限',
    REQUEST_CANCELLED: '请求已取消',
    REQUEST_TIMEOUT: '请求超时',
    QUERY_TIMEOUT: '数据库查询超时',
    PYTHON_EXECUTION_FAILED: 'Python 执行失败',
    PYTHON_CAPACITY_EXCEEDED: 'Python 执行并发已用尽，请稍后重试',
    SQL_SYNTAX_UNSUPPORTED: 'SQL 语法不合法或不受支持',
    SCHEMA_UPGRADE_REQUIRED: '服务端数据库结构已过期，需要升级',
    CLI_VERSION_INVALID: 'CLI 版本请求头缺失或格式非法',
    CLI_VERSION_UNSUPPORTED: 'CLI 版本低于最低要求',
    SQL_TERMINATION_UNCONFIRMED: '已请求取消，但数据库任务终止尚未确认',
    MODEL_EXECUTION_FAILED: '模型请求失败',
    TABLE_HIDDEN: '该表已隐藏，不能参与当前查询',
    NO_ACTIVE_DATASOURCE: '当前没有可用的数据源',
    UNSUPPORTED_DATASOURCE_TYPE: '不支持该数据源类型',
    JDBC_DRIVER_NOT_FOUND: '后端未安装对应数据库的 JDBC 驱动',
    INVALID_RELATION_TYPE: '关系类型不合法',
    DATA_CONFLICT: '请稍后再试',
    METRIC_KEY_DUPLICATE: '同一数据源存在重复的指标标识，请联系管理员处理',
    MCP_SERVER_NAME_ALREADY_EXISTS: 'MCP 服务名称已存在，请更换名称',
    MODEL_CONFIG_NAME_ALREADY_EXISTS: '模型配置名称已存在，请更换名称',
    MODEL_ENDPOINT_NAME_ALREADY_EXISTS: '模型端点名称已存在，请更换名称',
    MODEL_ENDPOINT_REFERENCED: '模型端点仍被模型配置引用，无法删除',
    USER_PAT_LIMIT_EXCEEDED: '活跃的个人访问令牌数量已达上限',
    ROLE_NAME_ALREADY_EXISTS: '角色名称已存在，请更换名称',
    ROLE_REFERENCED_BY_USERS: '角色仍被用户使用，无法删除',
    ROLE_HAS_ACTIVE_INVITE_CODES: '角色仍有启用中的邀请码，请确认是否一并禁用',
    RELATION_ALREADY_EXISTS: '相同表和连接字段的关系已存在',
    RELATION_METADATA_INVALID: '关系引用的表或字段不可用',
    DOMAIN_NAME_ALREADY_EXISTS: '业务域名称已存在，请更换名称',
    DOMAIN_DEFAULT_PROTECTED: '默认域不可重命名或删除',
    DOMAIN_IN_USE: '业务域仍被表引用，无法删除',
    USERNAME_ALREADY_EXISTS: '用户名已存在，请更换用户名后重试',
    INVITE_CODE_INVALID: '邀请码无效或已过期，请确认后重试',
    INVITE_CODE_USAGE_CONFLICT: '邀请码正在被使用，请稍后重试',
    METRIC_CLARIFICATION_REQUIRED: '指标选择需要先确认口径',
    BOUND_DATASOURCE_UNAVAILABLE: '会话绑定的数据源已不可用',
    METHOD_NOT_ALLOWED: '请求方法不受支持',
    UNSUPPORTED_MEDIA_TYPE: '不支持的请求内容类型',
    NOT_ACCEPTABLE: '无法返回客户端可接受的响应类型',
    PAYLOAD_TOO_LARGE: '请求或文件超过大小限制',
    CSV_NOT_CONFIGURED: 'CSV 导入未正确配置',
    CSV_DATASOURCE_DISABLED: 'CSV 数据源已禁用',
    CSV_FILE_INVALID: 'CSV 文件不合法',
    CSV_SCHEMA_INVALID: 'CSV 结构不合法',
    CSV_TASK_NOT_FOUND: 'CSV 导入任务不存在',
    CSV_TASK_STATE_CONFLICT: 'CSV 导入任务状态冲突',
    CSV_TABLE_NOT_READY: 'CSV 表尚未就绪',
    CSV_TABLE_REFERENCED: 'CSV 表仍被引用，无法操作',
    CSV_DELETE_FAILED: 'CSV 数据删除失败',
    SCHEMA_READ_FAILED: '读取数据库结构失败',
    MODEL_PROVIDER_UNAVAILABLE: '模型服务不可用',
    MODEL_AUTHENTICATION_FAILED: '模型鉴权失败',
    MODEL_NOT_CONFIGURED: '尚未配置可用模型',
    DATA_SERVICE_UNAVAILABLE: '数据服务不可用',
    OPERATION_FAILED: '操作失败',
    SQL_EXECUTION_FAILED: 'SQL 执行失败',
    DATA_ACCESS_FAILED: '数据访问失败',
    INTERNAL_ERROR: '服务器内部错误',
    REQUEST_FAILED: '请求失败',
    STREAM_INTERRUPTED: '响应中断',
  },
};

export default errors;
