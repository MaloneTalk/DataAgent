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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.service.semantic.SemanticMetadataQueryService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Read boundary for synced metadata; this service does not grant access or lock mutation targets.
 * Callers apply their data scope, and write services retain the datasource lock and transaction.
 * Single-object lookups expose absence as Optional. Empty selections mean no objects, never all.
 */
@Service
@RequiredArgsConstructor
public class SemanticMetadataQueryServiceImpl implements SemanticMetadataQueryService {
    private final TableInfoMapper tables;
    private final ColumnSemanticInfoMapper columns;

    @Override
    public IPage<TableInfo> tablePage(
            IPage<TableInfo> page,
            TableSemanticPageQuery query,
            boolean descending,
            Integer roleId) {
        return tables.selectPageByDatasourceId(page, query, descending, roleId);
    }

    @Override
    public List<TableInfo> tables(Integer datasourceId) {
        return tables.selectByDatasourceId(datasourceId);
    }

    @Override
    public Optional<TableInfo> table(Integer datasourceId, String name) {
        return Optional.ofNullable(tables.selectByDatasourceIdAndTableName(datasourceId, name));
    }

    // Do not pass an empty IN selection to persistence: a skipped condition could widen the read.
    @Override
    public List<TableInfo> tables(Integer datasourceId, List<String> names) {
        return names.isEmpty()
                ? List.of()
                : tables.selectByDatasourceIdAndTableNames(datasourceId, names);
    }

    @Override
    public List<ColumnInfo> columns(Integer datasourceId) {
        return columns.selectByDatasourceId(datasourceId);
    }

    @Override
    public List<ColumnInfo> columns(Integer datasourceId, String table) {
        return columns.selectByDatasourceIdAndTableName(datasourceId, table);
    }

    @Override
    public List<ColumnInfo> columns(Integer datasourceId, List<String> tables) {
        return tables.isEmpty()
                ? List.of()
                : columns.selectByDatasourceIdAndTableNames(datasourceId, tables);
    }

    @Override
    public List<ColumnInfo> columnsByTableIds(Integer datasourceId, Set<Integer> tableIds) {
        return tableIds.isEmpty()
                ? List.of()
                : columns.selectByDatasourceIdAndTableIds(datasourceId, tableIds);
    }

    @Override
    public Optional<ColumnInfo> column(Integer datasourceId, String table, String column) {
        return Optional.ofNullable(
                columns.selectByDatasourceIdAndTableNameAndColumnName(datasourceId, table, column));
    }
}
