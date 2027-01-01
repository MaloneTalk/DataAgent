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

/** 可复用的错误恢复建议常量；仅表达下一步动作，同一建议可由多个错误类型引用。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ErrorHints {
    /** 检查并修正必填参数、类型和取值，供请求及字段校验复用。 */
    public static final String CORRECT_REQUEST_PARAMETERS = "请检查必填参数、参数类型和允许的取值，修正后重新提交。";

    /** 取得有效登录令牌或 PAT 后再请求。 */
    public static final String PROVIDE_VALID_CREDENTIALS = "请提供有效的登录 token 或 PAT 后再发起请求。";

    /** 读取表结构及逻辑关系后使用符合限制的 SELECT。 */
    public static final String USE_AUTHORIZED_SQL =
            "请先读取表结构和已启用的关系，再使用符合权限要求且包含所需 JOIN 关联键的 SELECT。";

    /** 刷新资源列表并选择有权访问的有效标识。 */
    public static final String REFRESH_AVAILABLE_RESOURCES = "请刷新可用资源列表，并使用已存在且有权访问的资源标识。";

    /** 用户名已被占用时更换用户名后重试。 */
    public static final String USERNAME_ALREADY_EXISTS = "请更换其他用户名后重新提交。";

    /** 修改密码时原密码不正确。 */
    public static final String INVALID_OLD_PASSWORD = "请输入正确的当前密码。";

    /** 缺少本地密码哈希的账号不支持重置密码。 */
    public static final String PASSWORD_RESET_UNSUPPORTED = "该账号缺少本地密码哈希，请联系管理员检查账号数据。";

    /** 邀请码无效、已禁用、已过期或使用次数已耗尽时重新确认邀请码。 */
    public static final String INVITE_CODE_INVALID = "请确认邀请码是否有效、已启用且未过期；如需帮助请联系管理员。";

    /** 邀请码并发注册冲突时重新提交请求。 */
    public static final String INVITE_CODE_USAGE_CONFLICT = "请稍后重新提交注册请求。";

    /** 使用已授权资源或申请权限，不绕过鉴权。 */
    public static final String REQUEST_AUTHORIZED_ACCESS = "请使用已授权的资源，或联系管理员授予访问权限；不要绕过权限检查。";

    /** 停止当前操作，等待用户新指令。 */
    public static final String WAIT_FOR_NEW_INSTRUCTION = "请停止当前操作，等待用户的新指令后再开始执行。";

    /** 确认原操作状态并减少工作量后再决定是否重试。 */
    public static final String VERIFY_COMPLETION_BEFORE_RETRY = "重试前请先确认原操作是否已完成，再减少处理量或等待服务恢复。";

    /** 缩小查询范围并优先在数据库聚合。 */
    public static final String REDUCE_QUERY_WORKLOAD = "请缩小查询时间范围、减少查询行数或 JOIN 数量，并优先在数据库中聚合后再重试。";

    /** 检查 Python 输出并修正代码及结果数据格式。 */
    public static final String CORRECT_PYTHON_RESULT =
            "请检查执行输出，修正 Python 代码，并将兼容 JSON 的数据行赋给 result。";

    /** 等待已有 Python 任务完成，避免重复并发提交。 */
    public static final String WAIT_FOR_PYTHON_CAPACITY = "请等待正在运行的 Python 任务完成后再重试，不要并发提交重复请求。";

    /** 检查目标数据库方言并简化 SELECT 语法。 */
    public static final String SIMPLIFY_SQL_DIALECT = "请检查 schema 和数据库方言，简化 SELECT，并移除不支持的语法。";

    /** 备份并升级应用数据库后重启服务。 */
    public static final String SCHEMA_UPGRADE_REQUIRED =
            "请备份数据库并停止后端，按 docs/getting-started.md 中的升级步骤完成迁移后重启服务。非管理员请联系维护者。";

    /** 提供合法的客户端 User-Agent 版本。 */
    public static final String CLIENT_VERSION_INVALID =
            "请提供符合 data-agent-cli/<major.minor.patch> 或 data-agent-dsh/<major.minor.patch> 格式的"
                    + " User-Agent，或升级对应客户端。";

    /** 升级客户端后重试。 */
    public static final String CLIENT_VERSION_UNSUPPORTED = "请升级对应客户端到服务端要求的最低版本或更高版本后再重试。";

    /** 确认旧数据库任务终止前不启动新查询。 */
    public static final String CONFIRM_DATABASE_TERMINATION =
            "在确认上一次执行已停止前，请勿发起新查询；请联系管理员检查仍在运行的数据库任务。";

    /** 检查模型服务可用性与请求限制。 */
    public static final String CHECK_MODEL_SERVICE = "请检查模型服务的可用性和请求限制，再重试模型请求。";

    /** 选择启用且已授权的数据源，必要时新建会话。 */
    public static final String SELECT_AVAILABLE_DATASOURCE =
            "请列出可用数据源，选择已启用且有权访问的数据源；若当前会话绑定已失效，请新建会话。";

    /** 会话绑定的模型不可用时重新配置。 */
    public static final String BOUND_MODEL_UNAVAILABLE = "请新建会话，或在当前会话中选择可用的模型配置。";

    /** 选择受支持的数据源类型或配置其集成。 */
    public static final String USE_SUPPORTED_DATASOURCE = "请选择受支持的数据源类型，或联系管理员配置相应的数据源集成。";

    /** 数据源连接失败时检查连接参数。 */
    public static final String DATASOURCE_CONNECTION_FAILED = "请检查地址、端口、数据库名、账号密码、驱动及网络后重试。";

    /** 留空只会保留旧值，明确提示需要重填的字段。 */
    public static final String DATASOURCE_PASSWORD_INVALID = "请在数据源管理中重新输入密码并保存。";

    public static final String DATASOURCE_URL_INVALID = "请在数据源管理中重新输入连接 URL 并保存。";
    public static final String MODEL_API_KEY_INVALID = "请在模型配置中重新输入 API Key 并保存。";

    /** 由管理员安装 JDBC 驱动并重试。 */
    public static final String INSTALL_JDBC_DRIVER = "请联系管理员在 JDBC 驱动管理中安装所需驱动后再重试。";

    /** 检查 Maven 坐标格式和版本范围。 */
    public static final String CHECK_JDBC_DRIVER_COORDINATES =
            "Maven 坐标格式应为 groupId:artifactId:version，且不支持版本范围或 SNAPSHOT。";

    /** 检查坐标及仓库是否包含该制品。 */
    public static final String CHECK_JDBC_DRIVER_ARTIFACT_NOT_FOUND =
            "请检查 groupId、artifactId、version 是否正确，以及配置的仓库是否包含该制品。";

    /** 检查网络和仓库服务后可重试。 */
    public static final String CHECK_JDBC_DRIVER_REPOSITORY = "请检查仓库地址、网络连接和仓库服务状态后重试。";

    /** JDBC 驱动运行时扩展已关闭时只能使用内置驱动。 */
    public static final String ENABLE_JDBC_DRIVER_RUNTIME_EXTENSION =
            "请联系管理员在应用配置中开启 JDBC 驱动运行时扩展，或改用已配置的内置驱动。";

    /** 重新提交安装。 */
    public static final String RETRY_JDBC_DRIVER_INSTALL = "请重新提交 JDBC 驱动安装。";

    /** 检查驱动 jar 内容或选择其他驱动版本。 */
    public static final String CHECK_JDBC_DRIVER_ARTIFACT =
            "请确认该 Maven 坐标是完整的 JDBC 驱动包，或更换驱动版本后重试。";

    /** 选择候选驱动类。 */
    public static final String SELECT_JDBC_DRIVER_CLASS = "请从候选列表中选择一个驱动类。";

    /** 先解除数据源对驱动的引用。 */
    public static final String REMOVE_JDBC_DRIVER_REFERENCES = "请先在数据源中改用其他驱动或删除引用该驱动的数据源。";

    /** 检查驱动版本和运行环境。 */
    public static final String CHECK_JDBC_DRIVER_RUNTIME = "请检查驱动版本、Java 运行环境和驱动依赖是否完整。";

    /** 根据支持的关系类型修正逻辑关系定义。 */
    public static final String USE_SUPPORTED_RELATION_TYPE = "请查看支持的关系类型，并提交有效的关系定义。";

    /** 刷新资源或任务状态后判断操作是否仍有必要。 */
    public static final String REFRESH_OPERATION_STATE = "请刷新当前资源或任务状态，再判断是否仍需执行此操作。";

    /** 名称已被占用时更换名称后重试。 */
    public static final String CHOOSE_ANOTHER_NAME = "请更换其他名称后重新提交。";

    /** 同一数据源存在重复指标 key 时先清理重复定义。 */
    public static final String METRIC_KEY_DUPLICATE = "请联系管理员清理重复的有效指标定义后再重试。";

    /** 指标口径未解析或已变化时重新读取。 */
    public static final String METRIC_RESOLUTION_STALE =
            "请在同一会话和数据源用 get_metric_caliber 重新读取该 metric_key，取得 RESOLVED 后再查询。";

    /** 指标定义仍被引用时先解除依赖。 */
    public static final String METRIC_DEFINITION_REFERENCED = "请先解除其他指标对该定义的依赖，再删除该定义。";

    /** 指标未绑定来源表。 */
    public static final String METRIC_SOURCE_MISSING = "请先在指标管理中绑定来源表，再重新检索。";

    /** 单次检索命中的独立指标过多。 */
    public static final String METRIC_SEARCH_LIMIT_EXCEEDED = "请拆分问题，每次检索最多 32 个指标。";

    /** 单组或整轮匹配了过多候选。 */
    public static final String METRIC_CANDIDATE_LIMIT_EXCEEDED = "请使用更具体的指标名称或完整 metric_key 重新检索。";

    /** 指标依赖超过限制时简化依赖关系。 */
    public static final String METRIC_DEPENDENCY_LIMIT_EXCEEDED = "请简化指标依赖关系，减少依赖节点后再保存。";

    /** 模型端点被引用时先解除配置引用。 */
    public static final String MODEL_ENDPOINT_REFERENCED = "请先删除或修改引用该端点的模型配置，再删除端点。";

    /** 活跃个人访问令牌达到上限时先吊销旧令牌。 */
    public static final String USER_PAT_LIMIT_EXCEEDED = "请先吊销不再使用的个人访问令牌，再创建新的令牌。";

    /** 角色仍被用户使用时先调整用户角色。 */
    public static final String ROLE_REFERENCED_BY_USERS = "请先将使用该角色的用户调整到其他角色，再删除该角色。";

    /** 角色存在启用中的邀请码时先禁用或确认一并禁用。 */
    public static final String ROLE_HAS_ACTIVE_INVITE_CODES = "请先禁用该角色下启用中的邀请码，或在删除时确认一并禁用。";

    /** 逻辑关系重复时编辑已有关系。 */
    public static final String RELATION_ALREADY_EXISTS = "请编辑已有关系并确认基数，不要重复创建相同连接字段的关系。";

    /** 逻辑关系引用的元数据不可用时先同步表结构。 */
    public static final String RELATION_METADATA_INVALID = "请先同步表结构并确保关联表及字段可用，再保存关系。";

    /** 默认业务域受保护时不要重命名或删除。 */
    public static final String DOMAIN_DEFAULT_PROTECTED = "默认域名称不可重命名，且默认域不可删除。";

    /** 业务域仍被表引用时先迁移表。 */
    public static final String DOMAIN_IN_USE = "请先将该域下的表迁移到其他域，再删除该域。";

    /** 请用户选择并确认指标后再查询或导出。 */
    public static final String CONFIRM_METRIC_SELECTION = "请让用户选择并确认目标指标，再查询或导出数据。";

    /** 使用接口文档规定的 HTTP 方法。 */
    public static final String USE_SUPPORTED_HTTP_METHOD = "请使用接口文档规定的 HTTP 方法。";

    /** 选择支持的 Content-Type 并对应编码请求体。 */
    public static final String USE_SUPPORTED_CONTENT_TYPE =
            "请将 Content-Type 设置为接口支持的格式，并按该格式编码请求体。";

    /** 将 Accept 设置为接口支持的响应类型。 */
    public static final String USE_SUPPORTED_ACCEPT_TYPE = "请将 Accept 设置为接口支持的响应格式。";

    /** 缩小输入或输出，先筛选或聚合数据。 */
    public static final String REDUCE_PAYLOAD_SIZE = "请减小输入或输出的数据量，先筛选或聚合数据后再请求。";

    /** 由管理员配置 CSV 托管数据源及写入连接。 */
    public static final String CONFIGURE_CSV_DATASOURCE = "请联系管理员配置 CSV 托管数据源及其专用写入连接。";

    /** CSV 托管数据源由管理员管理。 */
    public static final String CSV_DATASOURCE_MANAGED = "如需调整 CSV 托管数据源，请联系管理员。";

    /** CSV 任务当前状态不允许操作时刷新状态。 */
    public static final String CSV_TASK_OPERATION_NOT_ALLOWED = "请刷新导入任务状态，确认任务允许该操作后再试。";

    /** CSV 任务归属数据源不一致时核对数据源。 */
    public static final String CSV_TASK_DATASOURCE_MISMATCH = "请确认导入任务归属的 CSV 数据源与当前数据源一致。";

    /** CSV 表归属数据源不一致时重新选择表。 */
    public static final String CSV_TABLE_DATASOURCE_MISMATCH = "请选择当前数据源中已完成发布的 CSV 表。";

    /** 启用 CSV 托管数据源后再导入或查询。 */
    public static final String ENABLE_CSV_DATASOURCE = "请联系管理员启用 CSV 托管数据源，再导入或查询其中的表。";

    /** 修正 CSV 编码、分隔符、表头或文件大小后重新上传。 */
    public static final String CORRECT_CSV_FILE = "请检查 CSV 的编码、分隔符、表头和文件大小要求，修正后重新上传。";

    /** 核对字段类型与 CSV 实际值并修正不匹配项。 */
    public static final String CORRECT_CSV_COLUMN_TYPES = "请核对所选字段类型与 CSV 实际值，修正不匹配的字段定义或数据。";

    /** 核对任务与数据源，等待发布或先处理导入失败。 */
    public static final String WAIT_FOR_CSV_PUBLICATION = "请检查导入任务状态和数据源，等待发布完成或先处理导入失败，再查询该表。";

    /** 先处理依赖的指标和关系，再删除 CSV 表。 */
    public static final String REMOVE_CSV_REFERENCES = "请检查依赖该表的指标和关系，先解除这些引用，再删除该表。";

    /** 核对导入状态和未完成的清理后再决定是否重试删除。 */
    public static final String INSPECT_CSV_CLEANUP = "请刷新导入状态，并联系管理员检查未完成的清理，再重试删除。";

    /** 恢复数据源连接及元数据权限后刷新表结构。 */
    public static final String RESTORE_SCHEMA_ACCESS = "请检查数据源连接和元数据访问权限，连接恢复后再刷新 schema。";

    /** 表尚未同步时先同步数据库对象。 */
    public static final String TABLE_NOT_SYNCHRONIZED = "请先同步数据库对象，再配置相关语义信息。";

    /** 字段尚未同步时先同步表结构。 */
    public static final String COLUMN_NOT_SYNCHRONIZED = "请先同步表结构，并选择当前已同步且存在的字段。";

    /** 由管理员检查模型提供商配置及凭证。 */
    public static final String CHECK_MODEL_CONFIGURATION = "请联系管理员检查模型提供商配置和凭证，再继续操作。";

    /** 模型提供商不受支持时更换提供商。 */
    public static final String UNSUPPORTED_MODEL_PROVIDER = "请选择受支持的模型提供商。";

    /** 模型端点已禁用时启用或切换端点。 */
    public static final String MODEL_ENDPOINT_DISABLED = "请在模型端点管理中启用该端点，或选择其他可用端点。";

    /** 等待数据服务恢复，并核对操作状态后重试。 */
    public static final String WAIT_FOR_DATA_SERVICE = "请等待数据服务恢复，并确认原操作状态后再重试。";

    /** 核对操作状态并向管理员反馈业务码，避免重复提交。 */
    public static final String INSPECT_OPERATION_STATE = "请检查操作状态，并将 errorCode 反馈给管理员；避免重复提交同一操作。";

    /** 检查 SELECT、表结构和数据源，持续失败时检查日志。 */
    public static final String INSPECT_SQL_EXECUTION =
            "请检查 SELECT、schema 和数据源状态；若持续失败，请联系管理员查看服务端日志。";

    /** 重新执行来源查询，并使用新的 result_id。 */
    public static final String RECREATE_RESULT_SNAPSHOT = "请重新执行来源查询，并使用新的 result_id 继续分析。";

    /** 先筛选或聚合数据，再生成结果快照。 */
    public static final String REDUCE_RESULT_SNAPSHOT = "请先筛选或聚合数据，再生成新的结果快照。";

    /** Python 超时场景，建议先减少输入或计算量。 */
    public static final String PYTHON_TIMEOUT = "请减少输入行数或简化 Python 计算后再重试。";

    /** Python 取消场景，只有用户要求恢复时才重新执行。 */
    public static final String PYTHON_CANCELLED = "请停止当前 Python 任务，仅在用户要求恢复时重新执行。";

    /** Python 结果超限场景，需先减少结果行列。 */
    public static final String PYTHON_RESULT_LIMIT = "请先筛选或聚合数据，减少结果的行数或列数后再重试。";

    /** Python 分析失败场景，依据诊断修正代码、输入和 result 格式。 */
    public static final String PYTHON_ANALYSIS_FAILED =
            "请根据输出和 traceback 修正 Python 代码及输入类型，读取注入的 data 和 columns，并将兼容 JSON 的 dict 行列表赋给 result"
                    + " 后再重试。";

    /** Python 并发许可用尽场景，等待正在执行的任务完成。 */
    public static final String PYTHON_BUSY = "请等待正在运行的 Python 任务完成后再重试。";

    /** 工具未注册；message 的 %s 为请求的工具名。 */
    public static final String TOOL_NOT_FOUND = "请调用 GET /agent/tools，并使用已注册的工具名。";

    /** 缺少工具必填参数；message 与 hint 的 %s 均为字段名。 */
    public static final String TOOL_PARAMETER_MISSING = "请查看工具参数 schema，并提供必填字段：%s";

    /** 工具参数类型不匹配；message 与 hint 的 %s 均为字段名。 */
    public static final String TOOL_PARAMETER_INVALID = "请按工具 schema 为 %s 声明的类型传入参数值。";

    /** 模型调用了未提供的工具，需从当前可见工具定义中重新选择。 */
    public static final String SDK_TOOL_NOT_FOUND = "请从当前可用的工具定义中选择工具后再重试。";

    /** SDK 已返回字段错误原因，模型应按当前工具参数 schema 修正输入。 */
    public static final String TOOL_SCHEMA_INVALID = "请按当前工具的参数 schema 修正已指出的字段后再重试。";

    /** 查询可用数据源并明确传入 ID，无法判断业务意图时交由用户选择。 */
    public static final String TOOL_DATASOURCE_REQUIRED =
            "请调用 get_datasources，并传入可用的 datasource_id；若无法确定用户想使用哪个数据源，请让用户选择。";

    /** 移除 CTE 并保持 MySQL 5.7 兼容。 */
    public static final String SQL_USE_MYSQL57_SELECT = "请使用兼容 MySQL 5.7 的 SELECT。";

    /** 将不支持的查询结构改为普通 SELECT。 */
    public static final String SQL_USE_PLAIN_SELECT = "请改用普通 SELECT 查询。";

    /** 将重复表或别名产生的自连接拆成独立查询。 */
    public static final String SQL_SPLIT_SELF_JOINS = "请将 self-join 拆分为独立查询。";

    /** 使用完整已批准关系键，并按保持主表行粒度的方向连接。 */
    public static final String SQL_USE_APPROVED_JOIN_KEYS =
            "请使用已批准关系的完整关联键，并按保持主表行粒度的方向 JOIN；移除一对多 JOIN，或单独查询明细表。";

    /** 仅使用带显式限定等值键的 INNER 或 LEFT JOIN。 */
    public static final String SQL_USE_EXPLICIT_JOIN_KEYS =
            "请使用 INNER JOIN 或 LEFT JOIN，并明确写出带表名或别名限定的等值关联键。";

    /** 使用 AND 连接列等式，避免无法证明行粒度的 OR 或计算表达式。 */
    public static final String SQL_USE_CONJUNCTIVE_JOIN_KEYS =
            "请使用 AND 连接 alias.column = alias.column 形式的关联键；不支持 OR 或基于计算表达式的 JOIN。";

    /** 连接键必须覆盖目标表的完整物理主键。 */
    public static final String SQL_USE_COMPLETE_TARGET_KEY = "请使用目标表的完整主键。";

    /** 使用当前 schema 内的直接表引用，不使用派生表作为 JOIN 来源。 */
    public static final String SQL_USE_CURRENT_SCHEMA_TABLES =
            "请直接引用当前 schema 中的表；不支持将派生表作为 JOIN 来源。";

    /** 登录失败过多时等待锁定时间结束再重试。 */
    public static final String LOGIN_RATE_LIMITED = "请等待一段时间后再尝试登录，或联系管理员协助处理。";

    /** 用户名或密码错误时重新检查凭据。 */
    public static final String INVALID_CREDENTIALS = "请检查用户名和密码后重新登录。";

    /** 账号禁用时联系管理员处理。 */
    public static final String ACCOUNT_DISABLED = "账号已禁用，请联系管理员。";

    /** 强制改密时先完成密码修改并重新登录。 */
    public static final String PASSWORD_CHANGE_REQUIRED = "请先修改密码，然后重新登录后再继续操作。";

    /** 本地登录被禁用时改用已绑定的第三方平台登录。 */
    public static final String LOCAL_LOGIN_DISABLED = "请使用已绑定的第三方账号登录，或联系管理员恢复本地登录。";

    /** 操作会移除最后一种登录方式时先绑定或启用其他登录方式。 */
    public static final String LOCAL_LOGIN_LAST_METHOD_REQUIRED = "请先绑定至少一个已启用的第三方平台，或保持本地密码登录启用。";

    /** 平台停用会影响仅依赖该平台登录的用户时先恢复这些用户的本地登录。 */
    public static final String THIRD_PARTY_PROVIDER_REQUIRED_FOR_LOGIN =
            "请先为受影响用户启用本地登录或绑定其他第三方平台后再停用该平台。";

    /** 系统已初始化时使用已有账号登录，不能再次创建超级管理员。 */
    public static final String SYSTEM_ALREADY_INITIALIZED = "请使用已创建的管理员账号登录。";

    /** 第三方平台不可用时检查配置或选择其他登录方式。 */
    public static final String THIRD_PARTY_PROVIDER_NOT_FOUND = "请检查服务端第三方登录配置，或使用用户名密码登录。";

    /** 平台标识重复时更换编码。 */
    public static final String THIRD_PARTY_PROVIDER_CODE_ALREADY_EXISTS = "请更换未被使用的平台标识后重新提交。";

    /** 平台标识不可修改时使用原编码。 */
    public static final String THIRD_PARTY_PROVIDER_CODE_IMMUTABLE = "平台标识创建后不可修改，如需使用其他标识请新建平台配置。";

    /** 平台仍有绑定时先解绑或改为停用。 */
    public static final String THIRD_PARTY_PROVIDER_IN_USE = "请先解除该平台下所有用户绑定，或将该平台停用。";

    /** 配置无效时修正必填字段和 URL。 */
    public static final String THIRD_PARTY_PROVIDER_CONFIG_INVALID =
            "请检查平台配置的必填字段、URL 协议和参数名称后重新提交。";

    /** 密钥无法解密时检查主密钥并重新保存 client secret。 */
    public static final String THIRD_PARTY_CLIENT_SECRET_INVALID =
            "请确认 DATA_AGENT_MASTER_KEY 未发生变化，并重新保存该平台的 client secret。";

    /** 授权状态失效时重新发起登录或绑定。 */
    public static final String THIRD_PARTY_AUTH_STATE_INVALID = "请返回登录页或账号绑定页后重新发起授权。";

    /** 第三方平台请求失败时稍后重试或检查平台配置。 */
    public static final String THIRD_PARTY_AUTH_FAILED = "请稍后重试；若持续失败，请联系管理员检查第三方平台配置和网络。";

    /** 第三方平台权限不足时由管理员开通接口权限。 */
    public static final String THIRD_PARTY_AUTH_PERMISSION_DENIED = "请管理员在第三方平台控制台开通相应用户信息接口权限后重试。";

    /** 服务器 IP 不在白名单时由管理员加入可信 IP。 */
    public static final String THIRD_PARTY_AUTH_IP_NOT_ALLOWED =
            "请管理员在第三方平台后台将服务器出口 IP 加入可信 IP 白名单。";

    /** 客户端配置无效时检查凭证和回调地址。 */
    public static final String THIRD_PARTY_AUTH_CLIENT_INVALID =
            "请管理员检查第三方平台的 Client ID、Client Secret、回调地址或可信域名配置。";

    /** 授权码失效时重新发起授权。 */
    public static final String THIRD_PARTY_AUTH_CODE_INVALID = "请返回登录页或账号绑定页重新发起授权。";

    /** 授权范围配置无效时检查 Scopes。 */
    public static final String THIRD_PARTY_AUTH_SCOPE_INVALID = "请管理员检查第三方平台的授权范围（scope）配置。";

    /** 授权请求无效时检查授权地址和参数。 */
    public static final String THIRD_PARTY_AUTH_REQUEST_INVALID = "请管理员检查第三方平台的授权地址和参数配置。";

    /** 用户拒绝授权时重新发起并同意授权。 */
    public static final String THIRD_PARTY_AUTH_DENIED = "如需继续，请重新发起授权并同意平台授权。";

    /** 未绑定账号时先使用本地账号登录后绑定。 */
    public static final String THIRD_PARTY_ACCOUNT_NOT_BOUND =
            "请先使用本地账号登录，在账号绑定中绑定该第三方账号后再使用第三方登录。";

    /** 已绑定其他账号时先在原账号解绑。 */
    public static final String THIRD_PARTY_IDENTITY_ALREADY_BOUND =
            "该第三方账号已绑定其他本地账号，请先在原账号中解绑，或联系管理员处理。";

    /** 当前账号已有平台绑定时先解绑。 */
    public static final String THIRD_PARTY_PROVIDER_ALREADY_BOUND =
            "当前账号已绑定该平台，请先解绑原绑定后再绑定新的第三方账号。";

    /** 交换码失效时重新发起第三方登录。 */
    public static final String THIRD_PARTY_EXCHANGE_CODE_INVALID = "请返回登录页重新发起第三方登录。";

    /** 请求过频时稍后重试。 */
    public static final String REQUEST_RATE_LIMITED = "请稍后重试，避免短时间内重复提交请求。";

    /** 当前部署关闭二次验证时说明配置入口。 */
    public static final String SECOND_FACTOR_DISABLED =
            "当前部署已关闭二次验证机制，如需启用请联系管理员修改 auth.second-factor.enabled 配置。";

    /** 完成二次验证后重试敏感操作。 */
    public static final String SECOND_FACTOR_REQUIRED = "请先完成 TOTP、Passkey 或恢复码验证，再重试当前操作。";

    /** 引导用户在个人中心绑定二次验证因子。 */
    public static final String SECOND_FACTOR_SETUP_REQUIRED =
            "请前往个人中心的二次验证页面绑定 TOTP 或 Passkey 后再继续。";

    /** 检查验证码并避免重复使用。 */
    public static final String SECOND_FACTOR_CODE_INVALID = "请检查验证码是否正确，等待下一个验证码后重新提交，不要重复使用旧验证码。";

    /** 检查主密钥并重新绑定 TOTP。 */
    public static final String SECOND_FACTOR_SECRET_INVALID =
            "请确认 DATA_AGENT_MASTER_KEY 未发生变化，并重新绑定 TOTP。";

    /** 如需更换 TOTP 先关闭当前绑定。 */
    public static final String SECOND_FACTOR_ALREADY_ENABLED =
            "当前账号已启用 TOTP；如需更换设备，请先通过二次验证后关闭旧绑定。";

    /** 角色强制时通过管理员调整角色策略。 */
    public static final String SECOND_FACTOR_REQUIRED_BY_ROLE =
            "当前角色强制要求二次验证，个人无法关闭；如需豁免请联系管理员调整角色策略。";

    /** 先关闭个人开关或绑定其他因子。 */
    public static final String SECOND_FACTOR_LAST_FACTOR_REQUIRED =
            "请先绑定其他验证因子，或关闭个人强制开关后再删除最后一个因子。";

    /** 使用新的恢复码或重新生成恢复码。 */
    public static final String RECOVERY_CODE_INVALID = "请检查恢复码是否输入正确；每个恢复码只能使用一次，如需更多请重新生成。";

    /** 先通过已有因子生成恢复码。 */
    public static final String RECOVERY_CODES_NOT_GENERATED = "请先完成一次二次验证后重新生成恢复码。";

    /** 联系管理员开启 Passkey 能力。 */
    public static final String PASSKEY_DISABLED = "当前部署未开启 Passkey，请使用 TOTP 或恢复码验证。";

    /** 检查 Passkey 的 RP ID 与允许来源配置。 */
    public static final String PASSKEY_CONFIG_INVALID =
            "请检查服务端 Passkey 的 rp-id 与 allowed-origins 配置。";

    /** 重新发起 Passkey 验证。 */
    public static final String PASSKEY_CHALLENGE_INVALID = "请重新发起 Passkey 验证。";

    /** 重新尝试 Passkey 验证或改用其他方式。 */
    public static final String PASSKEY_VERIFICATION_FAILED =
            "请确认使用的是当前站点注册的 Passkey 后重试，或改用 TOTP/恢复码。";

    /** 刷新凭证列表后重试。 */
    public static final String PASSKEY_CREDENTIAL_NOT_FOUND = "请刷新 Passkey 凭证列表，选择当前账号下的有效凭证。";

    /** 删除不再使用的 Passkey 后重试。 */
    public static final String PASSKEY_CREDENTIAL_LIMIT_EXCEEDED = "请先删除不再使用的 Passkey 凭证后再添加新的凭证。";

    /** 在具备终端的命令行或浏览器中完成验证。 */
    public static final String SECOND_FACTOR_INTERACTIVE_UNAVAILABLE =
            "请在交互式终端中输入 TOTP，或在浏览器中打开验证页面完成二次验证。";

    /** 重新创建验证会话。 */
    public static final String SECOND_FACTOR_VERIFICATION_SESSION_INVALID = "验证会话无效或已过期，请重新发起当前操作。";
}
