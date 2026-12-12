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
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.model.dto.TableSemanticPageQuery;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TableInfoMapper extends AuditableMapper<TableInfo> {

    /** 显式 SET 保留 null 清空语义；JSON 业务键仍使用原 TypeHandler，不连带更新物理缓存。 */
    default int updateSemanticFields(TableInfo table) {
        return update(
                Wrappers.<TableInfo>update()
                        .eq("id", table.getId())
                        .set("table_description", table.getTableDescription())
                        .set("data_granularity", table.getDataGranularity())
                        .set(
                                "business_key_columns_json",
                                table.getBusinessKeyColumns(),
                                "typeHandler=com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler")
                        .set("domain", table.getDomain())
                        .set(table.getIsVisible() != null, "is_visible", table.getIsVisible()));
    }

    default int updatePhysicalCacheFields(TableInfo table) {
        return update(
                Wrappers.<TableInfo>update()
                        .eq("id", table.getId())
                        .set(table.getTableName() != null, "table_name", table.getTableName())
                        .set(table.getObjectType() != null, "object_type", table.getObjectType())
                        .set("physical_table_description", table.getPhysicalTableDescription())
                        .set(
                                table.getPhysicalStatus() != null,
                                "physical_status",
                                table.getPhysicalStatus()));
    }

    default int fillSemanticDescriptionIfBlank(Integer id, String description) {
        return update(
                Wrappers.<TableInfo>update()
                        .eq("id", id)
                        .and(q -> q.isNull("table_description").or().eq("table_description", ""))
                        .set("table_description", description));
    }

    default int resetSemanticFieldsByIds(Integer datasourceId, List<Integer> ids) {
        return update(
                Wrappers.<TableInfo>update()
                        .eq("datasource_id", datasourceId)
                        .in("id", ids)
                        .and(q -> q.isNull("physical_status").or().ne("physical_status", 0))
                        .setSql("table_description = physical_table_description")
                        .set("data_granularity", null)
                        .set("business_key_columns_json", null)
                        .set("domain", "default")
                        .set("is_visible", true));
    }

    default int deletePhysicalMissingByIds(Integer datasourceId, List<Integer> ids) {
        return delete(
                Wrappers.<TableInfo>query()
                        .eq("datasource_id", datasourceId)
                        .in("id", ids)
                        .eq("physical_status", 0));
    }

    default List<TableInfo> selectByDatasourceId(Integer datasourceId) {
        return selectList(
                Wrappers.<TableInfo>lambdaQuery()
                        .eq(TableInfo::getDatasourceId, datasourceId)
                        .orderByAsc(TableInfo::getTableName, TableInfo::getId));
    }

    default List<TableInfo> selectByDatasourceIdForUpdate(Integer datasourceId) {
        return selectList(
                Wrappers.<TableInfo>lambdaQuery()
                        .eq(TableInfo::getDatasourceId, datasourceId)
                        .orderByAsc(TableInfo::getId)
                        .last("FOR UPDATE"));
    }

    IPage<TableInfo> selectPageByDatasourceId(
            IPage<TableInfo> page,
            @Param("query") TableSemanticPageQuery query,
            @Param("sortDescending") boolean sortDescending,
            @Param("roleId") Integer roleId);

    default TableInfo selectByDatasourceIdAndTableName(Integer datasourceId, String tableName) {
        return selectOne(
                Wrappers.<TableInfo>lambdaQuery()
                        .eq(TableInfo::getDatasourceId, datasourceId)
                        .apply("LOWER(table_name) = LOWER({0})", tableName)
                        .last("LIMIT 1"));
    }

    default List<TableInfo> selectByDatasourceIdAndTableNames(
            Integer datasourceId, List<String> tableNames) {
        return selectList(
                Wrappers.<TableInfo>query()
                        .eq("datasource_id", datasourceId)
                        .apply(
                                caseInsensitiveTableNamesSql(tableNames.size()),
                                tableNames.toArray())
                        .orderByAsc("table_name", "id"));
    }

    int batchUpsertPhysicalCache(@Param("tables") List<TableInfo> tables);

    default int markPhysicalMissingByDatasourceIdAndTableNames(
            Integer datasourceId, List<String> tableNames, LocalDateTime now) {
        return update(
                Wrappers.<TableInfo>update()
                        .eq("datasource_id", datasourceId)
                        .apply(
                                caseInsensitiveTableNamesSql(tableNames.size()),
                                tableNames.toArray())
                        .and(q -> q.isNull("physical_status").or().ne("physical_status", 0))
                        .set("physical_status", 0));
    }

    default int markPhysicalMissingByIds(List<Integer> ids, LocalDateTime now) {
        return update(
                Wrappers.<TableInfo>update()
                        .in("id", ids)
                        .and(q -> q.isNull("physical_status").or().ne("physical_status", 0))
                        .set("physical_status", 0));
    }

    default int countByDomain(String domain) {
        return selectCount(Wrappers.<TableInfo>query().apply("LOWER(domain) = LOWER({0})", domain))
                .intValue();
    }

    default int updateDomain(String oldDomain, String newDomain, LocalDateTime now) {
        return update(
                Wrappers.<TableInfo>update()
                        .apply("LOWER(domain) = LOWER({0})", oldDomain)
                        .set("domain", newDomain));
    }

    default int deleteImportedTable(Integer datasourceId, String tableName) {
        return delete(
                Wrappers.<TableInfo>lambdaQuery()
                        .eq(TableInfo::getDatasourceId, datasourceId)
                        .eq(TableInfo::getTableName, tableName));
    }

    /** 值始终作为绑定参数传入，大小写转换交给数据库，保持旧 XML 的比较规则。 */
    private String caseInsensitiveTableNamesSql(int size) {
        String parameters =
                IntStream.range(0, size)
                        .mapToObj(index -> "LOWER({" + index + "})")
                        .collect(Collectors.joining(", "));
        return "LOWER(table_name) IN (" + parameters + ")";
    }
}
