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
package io.github.malonetalk.service.semantic.impl;

import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.datasource.DatasourceQueryService;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import io.github.malonetalk.service.semantic.SemanticObjectQueryService;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 数据源权限配置需要的语义表和字段视图。 */
@Service
@RequiredArgsConstructor
public class SemanticObjectQueryServiceImpl implements SemanticObjectQueryService {
    private final DatasourceQueryService datasources;
    private final SemanticMetadataQueryService metadata;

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
}
