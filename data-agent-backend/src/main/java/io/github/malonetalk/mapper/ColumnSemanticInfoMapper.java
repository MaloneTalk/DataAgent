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
package io.github.malonetalk.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.entity.ColumnInfo;
import io.github.malonetalk.model.dto.ColumnSemanticPageQuery;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ColumnSemanticInfoMapper extends AuditableMapper<ColumnInfo> {

    List<ColumnInfo> selectByDatasourceId(@Param("datasourceId") Integer datasourceId);

    List<ColumnInfo> selectByDatasourceIdForUpdate(@Param("datasourceId") Integer datasourceId);

    List<ColumnInfo> selectByDatasourceIdAndTableName(
            @Param("datasourceId") Integer datasourceId, @Param("tableName") String tableName);

    List<ColumnInfo> selectByDatasourceIdAndTableNames(
            @Param("datasourceId") Integer datasourceId,
            @Param("tableNames") List<String> tableNames);

    List<ColumnInfo> selectByDatasourceIdAndTableIds(
            @Param("datasourceId") Integer datasourceId, @Param("tableIds") Set<Integer> tableIds);

    IPage<ColumnInfo> selectPageByDatasourceIdAndTableName(
            IPage<ColumnInfo> page,
            @Param("query") ColumnSemanticPageQuery query,
            @Param("sortDescending") boolean sortDescending,
            @Param("roleId") Integer roleId);

    ColumnInfo selectByDatasourceIdAndTableNameAndColumnName(
            @Param("datasourceId") Integer datasourceId,
            @Param("tableName") String tableName,
            @Param("columnName") String columnName);

    int batchUpsertPhysicalCache(@Param("columns") List<ColumnInfo> columns);

    default int updateSemanticFields(ColumnInfo column) {
        return update(
                Wrappers.<ColumnInfo>update()
                        .eq("id", column.getId())
                        .set("column_description", column.getColumnDescription())
                        .set("semantic_type", column.getSemanticType())
                        .set(column.getIsVisible() != null, "is_visible", column.getIsVisible()));
    }

    default int updatePhysicalCacheFields(ColumnInfo column) {
        return update(
                Wrappers.<ColumnInfo>update()
                        .eq("id", column.getId())
                        .set(column.getColumnName() != null, "column_name", column.getColumnName())
                        .set("physical_column_description", column.getPhysicalColumnDescription())
                        .set("type_name", column.getTypeName())
                        .set("primary_key", column.getPrimaryKey())
                        .set("index_info", column.getIndexInfo())
                        .set(
                                column.getPhysicalStatus() != null,
                                "physical_status",
                                column.getPhysicalStatus()));
    }

    default int fillSemanticDescriptionIfBlank(Integer id, String description) {
        return update(
                Wrappers.<ColumnInfo>update()
                        .eq("id", id)
                        .and(q -> q.isNull("column_description").or().eq("column_description", ""))
                        .set("column_description", description));
    }

    default int markPhysicalMissingByIds(List<Integer> ids, LocalDateTime now) {
        return update(
                Wrappers.<ColumnInfo>update()
                        .in("id", ids)
                        .and(q -> q.isNull("physical_status").or().ne("physical_status", 0))
                        .set("physical_status", 0));
    }

    int resetSemanticFieldsByIds(
            @Param("datasourceId") Integer datasourceId, @Param("ids") List<Integer> ids);

    int deletePhysicalMissingByIds(
            @Param("datasourceId") Integer datasourceId, @Param("ids") List<Integer> ids);
}
