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
package io.github.malonetalk.helper.permission;

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.PermissionPresetBo;
import java.util.Arrays;
import java.util.List;

/** 预置常用功能权限组合供角色授权页面快速勾选；不授予数据源表列范围。 */
public final class PermissionPresetHelper {
    private static final List<PermissionPresetBo> PRESETS =
            List.of(
                    new PermissionPresetBo(
                            "analysis",
                            "数据分析用户",
                            "智能问数、SQL/Python 分析、会话与导出、报告与证据查看、SQL 评价",
                            codes(
                                    PermissionEnum.ANALYSIS_CHAT_USE,
                                    PermissionEnum.ANALYSIS_SQL_EXECUTE,
                                    PermissionEnum.ANALYSIS_PYTHON_EXECUTE,
                                    PermissionEnum.DATA_SCHEMA_READ,
                                    PermissionEnum.DATA_DATASOURCE_READ,
                                    PermissionEnum.ANALYSIS_SESSION_READ,
                                    PermissionEnum.ANALYSIS_SESSION_DELETE,
                                    PermissionEnum.ANALYSIS_SESSION_DEBUG,
                                    PermissionEnum.ANALYSIS_SESSION_READ_ALL,
                                    PermissionEnum.ANALYSIS_SESSION_DELETE_ALL,
                                    PermissionEnum.SEMANTIC_DOMAIN_READ,
                                    PermissionEnum.SEMANTIC_TABLE_READ,
                                    PermissionEnum.SEMANTIC_COLUMN_READ,
                                    PermissionEnum.SEMANTIC_RELATION_READ,
                                    PermissionEnum.SEMANTIC_METRIC_READ,
                                    PermissionEnum.SYS_MODEL_READ,
                                    PermissionEnum.ASSET_REPORT_GENERATE,
                                    PermissionEnum.ASSET_REPORT_READ,
                                    PermissionEnum.ASSET_EXPORT_CREATE,
                                    PermissionEnum.ASSET_EXPORT_READ,
                                    PermissionEnum.ASSET_EXPORT_DOWNLOAD,
                                    PermissionEnum.ASSET_EXPORT_DELETE,
                                    PermissionEnum.ASSET_EVIDENCE_READ,
                                    PermissionEnum.ASSET_EVIDENCE_FEEDBACK,
                                    PermissionEnum.ACCESS_PAT_MANAGE)),
                    new PermissionPresetBo(
                            "semantic-admin",
                            "语义管理员",
                            "维护领域、表列语义、逻辑关系和指标口径",
                            codes(
                                    PermissionEnum.DATA_SCHEMA_READ,
                                    PermissionEnum.SEMANTIC_DOMAIN_READ,
                                    PermissionEnum.SEMANTIC_DOMAIN_CREATE,
                                    PermissionEnum.SEMANTIC_DOMAIN_UPDATE,
                                    PermissionEnum.SEMANTIC_DOMAIN_DELETE,
                                    PermissionEnum.SEMANTIC_TABLE_READ,
                                    PermissionEnum.SEMANTIC_TABLE_UPDATE,
                                    PermissionEnum.SEMANTIC_TABLE_SYNC,
                                    PermissionEnum.SEMANTIC_COLUMN_READ,
                                    PermissionEnum.SEMANTIC_COLUMN_UPDATE,
                                    PermissionEnum.SEMANTIC_RELATION_READ,
                                    PermissionEnum.SEMANTIC_RELATION_CREATE,
                                    PermissionEnum.SEMANTIC_RELATION_UPDATE,
                                    PermissionEnum.SEMANTIC_RELATION_DELETE,
                                    PermissionEnum.SEMANTIC_METRIC_READ,
                                    PermissionEnum.SEMANTIC_METRIC_CREATE,
                                    PermissionEnum.SEMANTIC_METRIC_UPDATE,
                                    PermissionEnum.SEMANTIC_METRIC_DELETE)),
                    new PermissionPresetBo(
                            "datasource-admin",
                            "数据源管理员",
                            "维护数据源连接、结构同步和 CSV 导入",
                            codes(
                                    PermissionEnum.DATA_DATASOURCE_READ,
                                    PermissionEnum.DATA_DATASOURCE_CREATE,
                                    PermissionEnum.DATA_DATASOURCE_UPDATE,
                                    PermissionEnum.DATA_DATASOURCE_DELETE,
                                    PermissionEnum.DATA_DATASOURCE_SET_STATUS,
                                    PermissionEnum.JDBC_DRIVER_READ,
                                    PermissionEnum.JDBC_DRIVER_MANAGE,
                                    PermissionEnum.DATA_SCHEMA_READ,
                                    PermissionEnum.DATA_CSV_IMPORT,
                                    PermissionEnum.DATA_CSV_DELETE,
                                    PermissionEnum.SEMANTIC_TABLE_SYNC)),
                    new PermissionPresetBo(
                            "user-role-admin",
                            "用户角色管理员",
                            "维护用户、角色、邀请码及其分配关系，不包含授权与超级管理员管理",
                            codes(
                                    PermissionEnum.SYS_USER_READ,
                                    PermissionEnum.SYS_USER_CREATE,
                                    PermissionEnum.SYS_USER_UPDATE,
                                    PermissionEnum.SYS_USER_SET_STATUS,
                                    PermissionEnum.SYS_USER_RESET_PASSWORD,
                                    PermissionEnum.SYS_USER_ASSIGN_ROLE,
                                    PermissionEnum.SYS_INVITE_READ,
                                    PermissionEnum.SYS_INVITE_MANAGE,
                                    PermissionEnum.SYS_ROLE_READ,
                                    PermissionEnum.SYS_ROLE_CREATE,
                                    PermissionEnum.SYS_ROLE_UPDATE,
                                    PermissionEnum.SYS_ROLE_DELETE,
                                    PermissionEnum.SYS_THIRD_PARTY_AUTH_READ,
                                    PermissionEnum.SYS_THIRD_PARTY_AUTH_MANAGE)),
                    new PermissionPresetBo(
                            "resource-admin",
                            "资源管理员",
                            "维护 MCP 配置、模型接入点、模型配置、报告和表格导出",
                            codes(
                                    PermissionEnum.SYS_MCP_READ,
                                    PermissionEnum.SYS_MCP_UPDATE,
                                    PermissionEnum.SYS_MCP_SET_STATUS,
                                    PermissionEnum.SYS_MODEL_READ,
                                    PermissionEnum.SYS_MODEL_UPDATE,
                                    PermissionEnum.SYS_MODEL_SET_STATUS,
                                    PermissionEnum.ASSET_REPORT_GENERATE,
                                    PermissionEnum.ASSET_REPORT_READ,
                                    PermissionEnum.ASSET_REPORT_DELETE,
                                    PermissionEnum.ASSET_EXPORT_CREATE,
                                    PermissionEnum.ASSET_EXPORT_READ,
                                    PermissionEnum.ASSET_EXPORT_DOWNLOAD,
                                    PermissionEnum.ASSET_EXPORT_DELETE)));

    private PermissionPresetHelper() {}

    /** 返回按固定顺序排列的权限预设；编码集合来自枚举，不包含仅限超级管理员的权限。 */
    public static List<PermissionPresetBo> presets() {
        return PRESETS;
    }

    private static List<String> codes(PermissionEnum... permissions) {
        return Arrays.stream(permissions).map(PermissionEnum::getCode).toList();
    }
}
