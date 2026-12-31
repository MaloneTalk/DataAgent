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
package io.github.malonetalk.helper.semantic;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.model.bo.JoinPathResultBo.ColumnPair;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.model.bo.RelationStatusBo;
import io.github.malonetalk.model.converter.LogicalRelationConverter;
import io.github.malonetalk.model.po.ColumnInfo;
import io.github.malonetalk.model.po.LogicalTableRelation;
import io.github.malonetalk.model.po.TableInfo;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 路径发现和 SQL 校验共用的关系规则：连接方向、字段配对、行粒度及目标主键完整性。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JoinRelationHelper {
    /** 在响应转换前统一计算关系失效原因及双向问题，转换器无需重复作出连接规则判断。 */
    public RelationStatusBo status(
            LogicalTableRelation relation,
            Map<Integer, TableInfo> tables,
            List<ColumnInfo> columns) {
        var invalid = invalidReason(relation, tables, columns);
        return new RelationStatusBo(
                invalid,
                invalid.map(List::of).orElseGet(() -> problems(relation, true, columns)),
                invalid.map(List::of).orElseGet(() -> problems(relation, false, columns)));
    }

    private final LogicalTableRelationHelper relationHelper;
    private final LogicalRelationConverter converter;

    /** 根据遍历方向生成连接边；已禁用或定义无效时返回 empty，搜索不得经过该关系。 */
    public Optional<JoinStep> describe(LogicalTableRelation relation, boolean forward) {
        if (!Boolean.TRUE.equals(relation.getIsEnabled())) return Optional.empty();
        try {
            var pairs = relationHelper.columnPairs(relation, forward);
            var type = LogicalTableRelationType.fromCode(relation.getRelationType());
            return Optional.of(
                    converter.toJoinStep(relation, forward, pairs, forward ? type : reverse(type)));
        } catch (BusinessException e) {
            log.warn("Skip invalid logical relation id={}: {}", relation.getId(), e.getMessage());
            return Optional.empty();
        }
    }

    /** 判断连接方向是否保持主表行粒度；仅多对一和一对一满足此条件。 */
    public boolean preservesRows(JoinStep step) {
        return step.cardinality() == LogicalTableRelationType.MANY_TO_ONE
                || step.cardinality() == LogicalTableRelationType.ONE_TO_ONE;
    }

    /** 检查自连接、字段配对及关系基数定义；定义有效时返回 empty。 */
    public Optional<String> definitionProblem(LogicalTableRelation relation) {
        if (normalizeIdentifier(relation.getSourceTableName())
                .equals(normalizeIdentifier(relation.getTargetTableName()))) {
            return Optional.of("源表和目标表不能相同，当前不支持自连接。");
        }
        try {
            relationHelper.columnPairs(relation, true);
            LogicalTableRelationType.fromCode(relation.getRelationType());
            return Optional.empty();
        } catch (BusinessException e) {
            return Optional.of(e.getMessage());
        }
    }

    /** 检查关系定义及两端表列可用性，返回首个失效原因；不读取额外元数据或执行授权。 */
    public Optional<String> invalidReason(
            LogicalTableRelation relation,
            Map<Integer, TableInfo> tables,
            List<ColumnInfo> columns) {
        var definition = definitionProblem(relation);
        if (definition.isPresent()) return definition;
        var pairs = relationHelper.columnPairs(relation, true);
        for (boolean source : List.of(true, false)) {
            Integer id = source ? relation.getSourceTableId() : relation.getTargetTableId();
            var table = Optional.ofNullable(tables.get(id));
            if (table.isEmpty()) return Optional.of("关联表未同步或已删除。");
            if (!SemanticAvailabilityHelper.isTableAvailable(table.get())) {
                return Optional.of(
                        table.get().getTableName()
                                + "："
                                + SemanticAvailabilityHelper.tableInvalidReason(table.get()));
            }
            for (var pair : pairs) {
                String name = source ? pair.from() : pair.to();
                var column =
                        columns.stream()
                                .filter(
                                        c ->
                                                id.equals(c.getTableId())
                                                        && normalizeIdentifier(name)
                                                                .equals(
                                                                        normalizeIdentifier(
                                                                                c.getColumnName())))
                                .findFirst();
                if (column.isEmpty())
                    return Optional.of(table.get().getTableName() + "." + name + "：字段未同步或已删除。");
                if (!SemanticAvailabilityHelper.isColumnAvailable(column.get())) {
                    return Optional.of(
                            table.get().getTableName()
                                    + "."
                                    + name
                                    + "："
                                    + SemanticAvailabilityHelper.columnInvalidReason(column.get()));
                }
            }
        }
        return Optional.empty();
    }

    /** 汇总指定遍历方向的连接问题；禁用或无效关系返回明确提示。 */
    public List<String> problems(
            LogicalTableRelation relation, boolean forward, List<ColumnInfo> metadata) {
        if (!Boolean.TRUE.equals(relation.getIsEnabled())) return List.of("关系已禁用。");
        return describe(relation, forward)
                .map(step -> problems(step, metadata))
                .orElseGet(() -> List.of("关系配置无效。"));
    }

    /** 校验连接字段是否覆盖目标表全部可用物理主键；无法证明目标唯一性时返回原因。 */
    public Optional<String> targetKeyProblem(
            String table, Collection<String> joinedColumns, List<ColumnInfo> metadata) {
        var primary =
                metadata.stream()
                        .filter(
                                column ->
                                        normalizeIdentifier(column.getTableName())
                                                .equals(normalizeIdentifier(table)))
                        .filter(column -> Boolean.TRUE.equals(column.getPrimaryKey()))
                        .toList();
        var joined = joinedColumns.stream().map(name -> normalizeIdentifier(name)).toList();
        if (primary.isEmpty()
                || primary.stream()
                        .anyMatch(
                                column ->
                                        !SemanticAvailabilityHelper.hasPhysicalColumn(column)
                                                || !joined.contains(
                                                        normalizeIdentifier(
                                                                column.getColumnName())))) {
            return Optional.of("无法确认 " + table + " 的唯一性：连接字段必须覆盖全部物理主键，且主键元数据可用。");
        }
        return Optional.empty();
    }

    /** 检查已生成连接边的行粒度与目标唯一性；无问题返回空列表。 */
    public List<String> problems(JoinStep step, List<ColumnInfo> metadata) {
        if (!preservesRows(step)) {
            return List.of(
                    step.fromTable()
                            + " -> "
                            + step.toTable()
                            + ": "
                            + (step.cardinality() == LogicalTableRelationType.FOREIGN_KEY
                                    ? "基数未知，请编辑关系并明确选择关系类型。"
                                    : "此方向可能放大主表记录，当前不允许直接 JOIN。"));
        }
        return targetKeyProblem(
                        step.toTable(),
                        step.columnPairs().stream().map(ColumnPair::to).toList(),
                        metadata)
                .map(List::of)
                .orElseGet(List::of);
    }

    private LogicalTableRelationType reverse(LogicalTableRelationType type) {
        return switch (type) {
            case MANY_TO_ONE -> LogicalTableRelationType.ONE_TO_MANY;
            case ONE_TO_MANY -> LogicalTableRelationType.MANY_TO_ONE;
            default -> type;
        };
    }
}
