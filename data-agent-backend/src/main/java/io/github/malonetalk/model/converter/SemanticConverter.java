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
package io.github.malonetalk.model.converter;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.bo.ColumnSemanticPageBo;
import io.github.malonetalk.model.bo.ColumnSemanticResponse;
import io.github.malonetalk.model.bo.RelationWorkspaceColumnResponse;
import io.github.malonetalk.model.bo.RelationWorkspaceResponse;
import io.github.malonetalk.model.bo.RelationWorkspaceTableResponse;
import io.github.malonetalk.model.bo.SemanticStatusBo;
import io.github.malonetalk.model.bo.TableSemanticResponse;
import io.github.malonetalk.model.dto.ColumnSemanticPageQuery;
import io.github.malonetalk.model.dto.ColumnSemanticUpdateRequest;
import io.github.malonetalk.model.dto.TableSemanticUpdateRequest;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.TableInfo;
import io.github.malonetalk.model.vo.BatchQueryVo;
import io.github.malonetalk.model.vo.RelationWorkspaceVo;
import io.github.malonetalk.utils.SemanticUtils;
import java.util.List;
import java.util.Optional;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

/** 转换已完成业务检查的语义字段和展示状态，不查询元数据或决定可见范围。 */
@Mapper(
        componentModel = "spring",
        uses = LogicalRelationConverter.class,
        imports = SemanticUtils.class,
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public abstract class SemanticConverter {

    /** 将工作区业务节点分页和关联边转换为 HTTP 响应。 */
    public abstract RelationWorkspaceVo toVo(RelationWorkspaceResponse workspace);

    /** 工作区节点复用统一 HTTP 分页格式。 */
    public BatchQueryVo<RelationWorkspaceTableResponse> toWorkspacePage(
            IPage<RelationWorkspaceTableResponse> nodes) {
        return BatchQueryConverter.toVo(nodes);
    }

    /** 仅复制可编辑的表语义字段；空白描述清空原值，业务键和物理状态由业务层单独维护。 */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(
            target = "tableDescription",
            expression = "java(SemanticUtils.trimToNull(request.tableDescription()))")
    @Mapping(
            target = "dataGranularity",
            expression = "java(SemanticUtils.trimToNull(request.dataGranularity()))")
    @Mapping(
            target = "domain",
            expression = "java(SemanticUtils.normalizeDomain(request.domain()))")
    @Mapping(target = "isVisible", source = "request.isVisible")
    public abstract void updateTableSemantic(
            TableSemanticUpdateRequest request, @MappingTarget TableInfo table);

    /** 将 HTTP 查询 DTO 与路径表名组装为 Service 使用的列语义查询对象。 */
    public ColumnSemanticPageBo toColumnPageBo(String tableName, ColumnSemanticPageQuery query) {
        return new ColumnSemanticPageBo(
                query.datasourceId(),
                tableName,
                query.page(),
                query.pageSize(),
                query.keyword(),
                query.sortOrder());
    }

    /** 复制可编辑的列语义字段，包括用空值清除描述和语义类型；不覆盖物理属性或审计时间。 */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(
            target = "columnDescription",
            expression = "java(SemanticUtils.trimToNull(request.columnDescription()))")
    @Mapping(target = "semanticType", source = "request.semanticType")
    @Mapping(target = "isVisible", source = "request.isVisible")
    public abstract void updateColumnSemantic(
            ColumnSemanticUpdateRequest request, @MappingTarget ColumnInfo column);

    /** 组装表语义响应，按调用方已经判定的权限隐藏业务键，保留可用性诊断。 */
    public TableSemanticResponse toResponse(
            TableInfo tableInfo,
            SemanticStatusBo status,
            Optional<String> businessKeyInvalidReason,
            boolean canReadKey) {
        Boolean isVisible = tableInfo.getIsVisible();
        boolean hasPhysicalTable = status.physical();
        return TableSemanticResponse.builder()
                .id(tableInfo.getId())
                .tableName(tableInfo.getTableName())
                .objectType(tableInfo.getObjectType())
                .domain(SemanticUtils.normalizeDomain(tableInfo.getDomain()))
                .physicalTableDescription(
                        SemanticUtils.trimToNull(tableInfo.getPhysicalTableDescription()))
                .tableDescription(SemanticUtils.trimToNull(tableInfo.getTableDescription()))
                .dataGranularity(SemanticUtils.trimToNull(tableInfo.getDataGranularity()))
                .businessKeyColumns(canReadKey ? tableInfo.getBusinessKeyColumns() : null)
                .businessKeyInvalidReason(canReadKey ? businessKeyInvalidReason.orElse(null) : null)
                .isVisible(isVisible)
                .hasPhysicalTable(hasPhysicalTable)
                .invalidReason(status.invalidReason().orElse(null))
                .updateTime(tableInfo.getUpdateTime())
                .build();
    }

    /** 组装列语义响应，物理存在性和可用性直接使用业务层提供的判定结果。 */
    public ColumnSemanticResponse toResponse(ColumnInfo columnInfo, SemanticStatusBo status) {
        boolean hasPhysicalColumn = status.physical();
        return ColumnSemanticResponse.builder()
                .id(columnInfo.getId())
                .columnName(columnInfo.getColumnName())
                .physicalColumnDescription(
                        SemanticUtils.trimToNull(columnInfo.getPhysicalColumnDescription()))
                .columnDescription(columnInfo.getColumnDescription())
                .semanticType(columnInfo.getSemanticType())
                .typeName(SemanticUtils.trimToNull(columnInfo.getTypeName()))
                .primaryKey(columnInfo.getPrimaryKey())
                .indexInfo(SemanticUtils.trimToNull(columnInfo.getIndexInfo()))
                .isVisible(columnInfo.getIsVisible())
                .hasPhysicalColumn(hasPhysicalColumn)
                .effective(status.available())
                .invalidReason(status.invalidReason().orElse(null))
                .updateTime(columnInfo.getUpdateTime())
                .build();
    }

    /** 将表及已过滤的字段组装为关系画布节点，优先展示人工维护的描述。 */
    public RelationWorkspaceTableResponse toWorkspaceTable(
            TableInfo tableInfo,
            List<RelationWorkspaceColumnResponse> columns,
            SemanticStatusBo status) {
        return RelationWorkspaceTableResponse.builder()
                .tableName(tableInfo.getTableName())
                .objectType(tableInfo.getObjectType())
                .domain(SemanticUtils.normalizeDomain(tableInfo.getDomain()))
                .description(
                        SemanticUtils.firstNonBlank(
                                tableInfo.getTableDescription(),
                                tableInfo.getPhysicalTableDescription()))
                .operable(status.available())
                .invalidReason(status.invalidReason().orElse(null))
                .columns(columns)
                .build();
    }

    /** 将字段与业务层计算的可用状态转换为画布字段，不重新判断操作权限。 */
    public RelationWorkspaceColumnResponse toWorkspaceColumn(
            ColumnInfo columnInfo, SemanticStatusBo status) {
        return RelationWorkspaceColumnResponse.builder()
                .columnName(columnInfo.getColumnName())
                .description(
                        SemanticUtils.firstNonBlank(
                                columnInfo.getColumnDescription(),
                                columnInfo.getPhysicalColumnDescription()))
                .typeName(SemanticUtils.trimToNull(columnInfo.getTypeName()))
                .primaryKey(columnInfo.getPrimaryKey())
                .operable(status.available())
                .invalidReason(status.invalidReason().orElse(null))
                .build();
    }
}
