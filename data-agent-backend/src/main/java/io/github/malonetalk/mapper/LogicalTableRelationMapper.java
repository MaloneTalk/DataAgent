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
import io.github.malonetalk.model.dto.RelationSemanticPageQuery;
import io.github.malonetalk.model.po.LogicalTableRelation;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface LogicalTableRelationMapper extends AuditableMapper<LogicalTableRelation> {

    LogicalTableRelation selectById(@Param("id") Integer id);

    List<LogicalTableRelation> selectByDatasourceId(@Param("datasourceId") Integer datasourceId);

    List<LogicalTableRelation> selectByDatasourceIdAndSourceTableIds(
            @Param("datasourceId") Integer datasourceId,
            @Param("sourceTableIds") Set<Integer> sourceTableIds);

    IPage<LogicalTableRelation> selectPageByDatasourceIdAndSourceTable(
            IPage<LogicalTableRelation> page,
            @Param("query") RelationSemanticPageQuery query,
            @Param("sortDescending") boolean sortDescending,
            @Param("roleId") Integer roleId);

    /** 编辑关系允许清空描述；用显式 SET，避免全局 ALWAYS 策略影响下方的单独启停操作。 */
    default int update(LogicalTableRelation relation) {
        return update(
                Wrappers.<LogicalTableRelation>lambdaUpdate()
                        .eq(LogicalTableRelation::getId, relation.getId())
                        .set(
                                relation.getSourceTableId() != null,
                                LogicalTableRelation::getSourceTableId,
                                relation.getSourceTableId())
                        .set(
                                relation.getSourceColumnNamesJson() != null,
                                LogicalTableRelation::getSourceColumnNamesJson,
                                relation.getSourceColumnNamesJson())
                        .set(
                                relation.getTargetTableId() != null,
                                LogicalTableRelation::getTargetTableId,
                                relation.getTargetTableId())
                        .set(
                                relation.getTargetColumnNamesJson() != null,
                                LogicalTableRelation::getTargetColumnNamesJson,
                                relation.getTargetColumnNamesJson())
                        .set(
                                relation.getRelationType() != null,
                                LogicalTableRelation::getRelationType,
                                relation.getRelationType())
                        .set(LogicalTableRelation::getDescription, relation.getDescription())
                        .set(
                                relation.getIsEnabled() != null,
                                LogicalTableRelation::getIsEnabled,
                                relation.getIsEnabled()));
    }

    default int updateEnabled(
            Integer id,
            Integer datasourceId,
            Integer sourceTableId,
            Boolean isEnabled,
            LocalDateTime updateTime) {
        return update(
                Wrappers.<LogicalTableRelation>lambdaUpdate()
                        .eq(LogicalTableRelation::getId, id)
                        .eq(LogicalTableRelation::getDatasourceId, datasourceId)
                        .eq(LogicalTableRelation::getSourceTableId, sourceTableId)
                        .set(LogicalTableRelation::getIsEnabled, isEnabled));
    }

    default int deleteById(Integer id, Integer datasourceId, Integer sourceTableId) {
        return delete(
                Wrappers.<LogicalTableRelation>lambdaQuery()
                        .eq(LogicalTableRelation::getId, id)
                        .eq(LogicalTableRelation::getDatasourceId, datasourceId)
                        .eq(LogicalTableRelation::getSourceTableId, sourceTableId));
    }

    default int deleteByIdsAndSourceTable(
            Integer datasourceId, Integer sourceTableId, List<Integer> ids) {
        return delete(
                Wrappers.<LogicalTableRelation>lambdaQuery()
                        .eq(LogicalTableRelation::getDatasourceId, datasourceId)
                        .eq(LogicalTableRelation::getSourceTableId, sourceTableId)
                        .in(LogicalTableRelation::getId, ids));
    }
}
