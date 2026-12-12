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
package io.github.malonetalk.service.datasource.impl;

import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.po.DatasourcePo;
import io.github.malonetalk.service.datasource.DatasourceMetadataQueryService;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 数据源权限配置需要的元数据视图和当前用户可选数据源。 */
@Service
@RequiredArgsConstructor
public class DatasourceMetadataQueryServiceImpl implements DatasourceMetadataQueryService {
    private final DatasourceQueryService datasources;
    private final SemanticMetadataQueryService metadata;
    private final DataPermissionService permissions;

    /** 先确认数据源存在，再读取同步后的表和视图元数据。 */
    @Override
    public List<TableInfo> objects(Integer datasourceId) {
        datasources.requireById(datasourceId);
        return metadata.tables(datasourceId);
    }

    @Override
    public List<String> tableNames(Integer datasourceId) {
        return objects(datasourceId).stream().map(TableInfo::getTableName).toList();
    }

    /** 一次读取并按表聚合列名，供角色授权配置使用。 */
    @Override
    public Map<String, List<String>> columns(Integer datasourceId) {
        datasources.requireById(datasourceId);
        return metadata.columns(datasourceId).stream()
                .collect(
                        Collectors.groupingBy(
                                ColumnInfo::getTableName,
                                Collectors.mapping(
                                        ColumnInfo::getColumnName, Collectors.toList())));
    }

    /** 按当前角色的表授权筛选数据源选项，保留其启停状态供界面展示。 */
    @Override
    public List<DatasourcePo> options(UserContextBo user) {
        return datasources.findAll().stream()
                .filter(datasource -> permissions.canDatasource(user, datasource.getId()))
                .toList();
    }
}
