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
                            "智能问数、SQL 执行和基础语义读取",
                            codes(
                                    PermissionEnum.ANALYSIS_CHAT_USE,
                                    PermissionEnum.ANALYSIS_SQL_EXECUTE,
                                    PermissionEnum.DATA_SCHEMA_READ,
                                    PermissionEnum.ANALYSIS_SESSION_READ,
                                    PermissionEnum.ANALYSIS_SESSION_DELETE,
                                    PermissionEnum.SEMANTIC_TABLE_READ,
                                    PermissionEnum.SEMANTIC_COLUMN_READ,
                                    PermissionEnum.SEMANTIC_RELATION_READ,
                                    PermissionEnum.SEMANTIC_METRIC_READ)),
                    new PermissionPresetBo(
                            "analysis-python-export",
                            "数据分析（含 Python 与导出）",
                            "在数据分析基础上允许 Python 计算和结果导出",
                            codes(
                                    PermissionEnum.ANALYSIS_CHAT_USE,
                                    PermissionEnum.ANALYSIS_SQL_EXECUTE,
                                    PermissionEnum.ANALYSIS_PYTHON_EXECUTE,
                                    PermissionEnum.DATA_SCHEMA_READ,
                                    PermissionEnum.ANALYSIS_SESSION_READ,
                                    PermissionEnum.ANALYSIS_SESSION_DELETE,
                                    PermissionEnum.SEMANTIC_TABLE_READ,
                                    PermissionEnum.SEMANTIC_COLUMN_READ,
                                    PermissionEnum.SEMANTIC_RELATION_READ,
                                    PermissionEnum.SEMANTIC_METRIC_READ,
                                    PermissionEnum.ASSET_EXPORT_CREATE,
                                    PermissionEnum.ASSET_EXPORT_READ,
                                    PermissionEnum.ASSET_EXPORT_DOWNLOAD,
                                    PermissionEnum.ASSET_EXPORT_DELETE)),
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
                                    PermissionEnum.DATA_SCHEMA_READ,
                                    PermissionEnum.DATA_CSV_IMPORT,
                                    PermissionEnum.DATA_CSV_DELETE,
                                    PermissionEnum.SEMANTIC_TABLE_SYNC)));

    private PermissionPresetHelper() {}

    /** 返回按固定顺序排列的权限预设；编码集合来自枚举，不包含仅限超级管理员的权限。 */
    public static List<PermissionPresetBo> presets() {
        return PRESETS;
    }

    private static List<String> codes(PermissionEnum... permissions) {
        return Arrays.stream(permissions).map(PermissionEnum::getCode).toList();
    }
}
