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

/** 可复用的错误恢复建议常量；仅表达下一步动作，同一建议可由多个错误类型引用。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ErrorHints {
    /** 检查并修正必填参数、类型和取值，供请求及字段校验复用。 */
    public static final String CORRECT_REQUEST_PARAMETERS =
            "Check the required parameters, types and allowed values, then submit corrected input.";

    /** 取得有效登录令牌或 PAT 后再请求。 */
    public static final String PROVIDE_VALID_CREDENTIALS =
            "Provide a valid login token or personal access token before repeating the request.";

    /** 读取表结构及逻辑关系后使用符合限制的 SELECT。 */
    public static final String USE_AUTHORIZED_SQL =
            "Read the table schema and enabled relations, then use a permitted SELECT with the"
                    + " required JOIN keys.";

    /** 刷新资源列表并选择有权访问的有效标识。 */
    public static final String REFRESH_AVAILABLE_RESOURCES =
            "Refresh the available resources and use an existing identifier that you are allowed to"
                    + " access.";

    /** 使用已授权资源或申请权限，不绕过鉴权。 */
    public static final String REQUEST_AUTHORIZED_ACCESS =
            "Use an authorized resource or ask an administrator to grant access. Do not bypass"
                    + " permission checks.";

    /** 停止当前操作，等待用户新指令。 */
    public static final String WAIT_FOR_NEW_INSTRUCTION =
            "Stop this operation and wait for a new user instruction before starting another"
                    + " execution.";

    /** 确认原操作状态并减少工作量后再决定是否重试。 */
    public static final String VERIFY_COMPLETION_BEFORE_RETRY =
            "Check whether the operation completed before retrying. Reduce the workload or wait for"
                    + " the service to recover.";

    /** 缩小查询范围并优先在数据库聚合。 */
    public static final String REDUCE_QUERY_WORKLOAD =
            "Reduce the queried time range, rows or joins and aggregate at the database before"
                    + " retrying.";

    /** 检查 Python 输出并修正代码及结果数据格式。 */
    public static final String CORRECT_PYTHON_RESULT =
            "Inspect the execution output, correct the Python code and assign JSON-compatible rows"
                    + " to result.";

    /** 等待已有 Python 任务完成，避免重复并发提交。 */
    public static final String WAIT_FOR_PYTHON_CAPACITY =
            "Wait for a running Python task to finish, then retry without launching parallel"
                    + " duplicate requests.";

    /** 检查目标数据库方言并简化 SELECT 语法。 */
    public static final String SIMPLIFY_SQL_DIALECT =
            "Check the schema and database dialect, simplify the SELECT and remove unsupported"
                    + " syntax.";

    /** 确认旧数据库任务终止前不启动新查询。 */
    public static final String CONFIRM_DATABASE_TERMINATION =
            "Do not start another query until the previous execution is confirmed stopped. Ask the"
                    + " administrator to check running database tasks.";

    /** 检查模型服务可用性与请求限制。 */
    public static final String CHECK_MODEL_SERVICE =
            "Check model service availability and request limits before retrying the model"
                    + " request.";

    /** 选择启用且已授权的数据源，必要时新建会话。 */
    public static final String SELECT_AVAILABLE_DATASOURCE =
            "List the available datasources and select an enabled, authorized datasource; create a"
                    + " new session if its binding is no longer valid.";

    /** 选择受支持的数据源类型或配置其集成。 */
    public static final String USE_SUPPORTED_DATASOURCE =
            "Choose a supported datasource type or ask an administrator to configure its"
                    + " integration.";

    /** 由管理员安装 JDBC 驱动并重启后端。 */
    public static final String INSTALL_JDBC_DRIVER =
            "Ask an administrator to install the required JDBC driver and restart the backend"
                    + " before retrying.";

    /** 根据支持的关系类型修正逻辑关系定义。 */
    public static final String USE_SUPPORTED_RELATION_TYPE =
            "Read the supported relation types and submit a valid relation definition.";

    /** 刷新资源或任务状态后判断操作是否仍有必要。 */
    public static final String REFRESH_OPERATION_STATE =
            "Refresh the current resource or task status before deciding whether the operation is"
                    + " still needed.";

    /** 请用户选择并确认指标后再查询或导出。 */
    public static final String CONFIRM_METRIC_SELECTION =
            "Ask the user to select the intended metric and confirm that choice before querying or"
                    + " exporting data.";

    /** 使用接口文档规定的 HTTP 方法。 */
    public static final String USE_SUPPORTED_HTTP_METHOD =
            "Use the HTTP method documented for this endpoint.";

    /** 选择支持的 Content-Type 并对应编码请求体。 */
    public static final String USE_SUPPORTED_CONTENT_TYPE =
            "Set Content-Type to a supported format and encode the request body accordingly.";

    /** 将 Accept 设置为接口支持的响应类型。 */
    public static final String USE_SUPPORTED_ACCEPT_TYPE =
            "Set Accept to a response format supported by this endpoint.";

    /** 缩小输入或输出，先筛选或聚合数据。 */
    public static final String REDUCE_PAYLOAD_SIZE =
            "Reduce the input or output size; filter or aggregate data before requesting it again.";

    /** 由管理员配置 CSV 托管数据源及写入连接。 */
    public static final String CONFIGURE_CSV_DATASOURCE =
            "Ask an administrator to configure the managed CSV datasource and its write"
                    + " connection.";

    /** 启用 CSV 托管数据源后再导入或查询。 */
    public static final String ENABLE_CSV_DATASOURCE =
            "Ask an administrator to enable the managed CSV datasource before importing or querying"
                    + " its tables.";

    /** 修正 CSV 编码、分隔符、表头或文件大小后重新上传。 */
    public static final String CORRECT_CSV_FILE =
            "Check the CSV encoding, delimiter, header and size requirements, then upload a"
                    + " corrected file.";

    /** 核对字段类型与 CSV 实际值并修正不匹配项。 */
    public static final String CORRECT_CSV_COLUMN_TYPES =
            "Compare the selected column types with the actual CSV values and correct the"
                    + " mismatched definition or data.";

    /** 核对任务与数据源，等待发布或先处理导入失败。 */
    public static final String WAIT_FOR_CSV_PUBLICATION =
            "Check the import task status and datasource. Wait for publication or resolve the"
                    + " import failure before querying the table.";

    /** 先处理依赖的指标和关系，再删除 CSV 表。 */
    public static final String REMOVE_CSV_REFERENCES =
            "Review the dependent metrics and relations and remove those references before deleting"
                    + " the table.";

    /** 核对导入状态和未完成的清理后再决定是否重试删除。 */
    public static final String INSPECT_CSV_CLEANUP =
            "Refresh the import status and ask an administrator to inspect incomplete cleanup"
                    + " before repeating the deletion.";

    /** 恢复数据源连接及元数据权限后刷新表结构。 */
    public static final String RESTORE_SCHEMA_ACCESS =
            "Check datasource connectivity and metadata permissions, then refresh the schema after"
                    + " the connection is available.";

    /** 由管理员检查模型提供商配置及凭证。 */
    public static final String CHECK_MODEL_CONFIGURATION =
            "Ask an administrator to check the model provider configuration and credentials before"
                    + " continuing.";

    /** 等待数据服务恢复，并核对操作状态后重试。 */
    public static final String WAIT_FOR_DATA_SERVICE =
            "Wait for the data service to recover and verify the operation status before retrying.";

    /** 核对操作状态并向管理员反馈业务码，避免重复提交。 */
    public static final String INSPECT_OPERATION_STATE =
            "Check the operation status and report the error code to an administrator. Avoid"
                    + " repeatedly submitting the same operation.";

    /** 检查 SELECT、表结构和数据源，持续失败时检查日志。 */
    public static final String INSPECT_SQL_EXECUTION =
            "Check the SELECT, schema and datasource status; ask an administrator to inspect the"
                    + " server logs if the failure persists.";

    /** 重新执行来源查询，并使用新的 result_id。 */
    public static final String RECREATE_RESULT_SNAPSHOT =
            "Execute the source query again and use the new result_id for further analysis.";

    /** 先筛选或聚合数据，再生成结果快照。 */
    public static final String REDUCE_RESULT_SNAPSHOT =
            "Filter or aggregate the data before generating another result snapshot.";

    /** Python 超时场景，建议先减少输入或计算量。 */
    public static final String PYTHON_TIMEOUT =
            "Reduce the input rows or simplify the Python computation before retrying.";

    /** Python 取消场景，只有用户要求恢复时才重新执行。 */
    public static final String PYTHON_CANCELLED =
            "Stop this Python task. Retry only if the user asks to resume.";

    /** Python 结果超限场景，需先减少结果行列。 */
    public static final String PYTHON_RESULT_LIMIT =
            "Filter or aggregate the data and reduce result rows or columns before retrying.";

    /** Python 分析失败场景，依据诊断修正代码、输入和 result 格式。 */
    public static final String PYTHON_ANALYSIS_FAILED =
            "Use the output and traceback to fix the Python code and input types. Read injected"
                + " data/columns and assign a JSON-compatible list of dict rows to result before"
                + " retrying.";

    /** Python 并发许可用尽场景，等待正在执行的任务完成。 */
    public static final String PYTHON_BUSY =
            "Wait for running Python executions to finish, then try again.";

    /** 工具未注册；message 的 %s 为请求的工具名。 */
    public static final String TOOL_NOT_FOUND =
            "Call GET /agent/tools and use one of the registered tool names.";

    /** 缺少工具必填参数；message 与 hint 的 %s 均为字段名。 */
    public static final String TOOL_PARAMETER_MISSING =
            "Read the tool parameter schema and provide the required field: %s";

    /** 工具参数类型不匹配；message 与 hint 的 %s 均为字段名。 */
    public static final String TOOL_PARAMETER_INVALID =
            "Use the value type declared for %s in the tool schema.";

    /** 模型调用了未提供的工具，需从当前可见工具定义中重新选择。 */
    public static final String SDK_TOOL_NOT_FOUND =
            "Choose a tool from the available tool definitions and retry.";

    /** SDK 已返回字段错误原因，模型应按当前工具参数 schema 修正输入。 */
    public static final String TOOL_SCHEMA_INVALID =
            "Correct the reported fields using this tool's parameter schema and retry.";

    /** 查询可用数据源并明确传入 ID，无法判断业务意图时交由用户选择。 */
    public static final String TOOL_DATASOURCE_REQUIRED =
            "Call get_datasources and provide an available datasource_id. Ask the user to choose"
                    + " if the intended datasource is unclear.";

    /** 移除 CTE 并保持 MySQL 5.7 兼容。 */
    public static final String SQL_USE_MYSQL57_SELECT = "Use a MySQL 5.7 compatible SELECT.";

    /** 将不支持的查询结构改为普通 SELECT。 */
    public static final String SQL_USE_PLAIN_SELECT = "Use a plain SELECT.";

    /** 将重复表或别名产生的自连接拆成独立查询。 */
    public static final String SQL_SPLIT_SELF_JOINS = "Split self-joins into separate queries.";

    /** 使用完整已批准关系键，并按保持主表行粒度的方向连接。 */
    public static final String SQL_USE_APPROVED_JOIN_KEYS =
            "Use complete approved keys in the row-preserving direction; remove one-to-many joins"
                    + " or query the detail table separately.";

    /** 仅使用带显式限定等值键的 INNER 或 LEFT JOIN。 */
    public static final String SQL_USE_EXPLICIT_JOIN_KEYS =
            "Use INNER/LEFT JOIN with explicit qualified equality keys.";

    /** 使用 AND 连接列等式，避免无法证明行粒度的 OR 或计算表达式。 */
    public static final String SQL_USE_CONJUNCTIVE_JOIN_KEYS =
            "Use alias.column = alias.column keys connected by AND; OR and expression-based joins"
                    + " are unsupported.";

    /** 连接键必须覆盖目标表的完整物理主键。 */
    public static final String SQL_USE_COMPLETE_TARGET_KEY = "Use the complete target primary key.";

    /** 使用当前 schema 内的直接表引用，不使用派生表作为 JOIN 来源。 */
    public static final String SQL_USE_CURRENT_SCHEMA_TABLES =
            "Use direct table sources in the current schema; derived-table joins are unsupported.";
}
