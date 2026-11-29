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
package io.github.malonetalk.service.semantic.relation;

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.entity.LogicalTableRelation;
import io.github.malonetalk.entity.TableInfo;
import io.github.malonetalk.enums.LogicalTableRelationType;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorCode;
import io.github.malonetalk.mapper.ColumnSemanticInfoMapper;
import io.github.malonetalk.mapper.LogicalTableRelationMapper;
import io.github.malonetalk.mapper.TableInfoMapper;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.JoinPathResultBo.ColumnPair;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Validate relation writes inside the caller's datasource lock and transaction. */
@Service
@RequiredArgsConstructor
public class RelationValidationService {
    private final TableInfoMapper tables;
    private final ColumnSemanticInfoMapper columns;
    private final LogicalTableRelationMapper relations;
    private final LogicalTableRelationHelper helper;
    private final JoinRelationPolicy policy;

    public void validate(LogicalTableRelation relation, DataPermissionScopeBo scope) {
        policy.definitionProblem(relation)
                .ifPresent(
                        problem -> {
                            throw BusinessException.of(ErrorCode.BAD_REQUEST, problem);
                        });
        if (LogicalTableRelationType.FOREIGN_KEY
                .getCode()
                .equalsIgnoreCase(relation.getRelationType())) {
            throw BusinessException.of(
                    ErrorCode.INVALID_RELATION_TYPE, "请明确选择关系基数，不能使用旧的 foreign_key 类型。");
        }
        if (!helper.isVisible(scope, relation)) throw BusinessException.of(ErrorCode.FORBIDDEN);
        var source = requireTable(relation.getDatasourceId(), relation.getSourceTableName(), scope);
        var target = requireTable(relation.getDatasourceId(), relation.getTargetTableName(), scope);
        relation.setSourceTableId(source.getId());
        relation.setTargetTableId(target.getId());
        var ids = Set.of(source.getId(), target.getId());
        var metadata = columns.selectByDatasourceIdAndTableIds(relation.getDatasourceId(), ids);
        policy.invalidReason(
                        relation, Map.of(source.getId(), source, target.getId(), target), metadata)
                .ifPresent(
                        problem -> {
                            throw BusinessException.of(ErrorCode.DATA_CONFLICT, problem);
                        });
        var pairs = normalizedPairs(relation, true);
        boolean duplicate =
                relations
                        .selectByDatasourceIdAndSourceTableIds(relation.getDatasourceId(), ids)
                        .stream()
                        .filter(existing -> !Objects.equals(existing.getId(), relation.getId()))
                        .anyMatch(existing -> sameConnection(existing, relation, pairs));
        if (duplicate) {
            throw BusinessException.of(ErrorCode.DATA_CONFLICT, "相同表和连接字段已存在关系，请编辑已有关系并确认基数。");
        }
    }

    private TableInfo requireTable(Integer datasourceId, String name, DataPermissionScopeBo scope) {
        scope.requireTable(name);
        return Optional.ofNullable(tables.selectByDatasourceIdAndTableName(datasourceId, name))
                .orElseThrow(() -> BusinessException.of(ErrorCode.RESOURCE_NOT_FOUND, "关联表尚未同步。"));
    }

    private boolean sameConnection(
            LogicalTableRelation existing, LogicalTableRelation relation, Set<ColumnPair> pairs) {
        boolean forward =
                existing.getSourceTableId().equals(relation.getSourceTableId())
                        && existing.getTargetTableId().equals(relation.getTargetTableId());
        boolean reverse =
                existing.getSourceTableId().equals(relation.getTargetTableId())
                        && existing.getTargetTableId().equals(relation.getSourceTableId());
        if (!forward && !reverse) return false;
        try {
            return pairs.equals(normalizedPairs(existing, forward));
        } catch (BusinessException e) {
            // A malformed legacy definition cannot describe an equivalent valid connection.
            return false;
        }
    }

    private Set<ColumnPair> normalizedPairs(LogicalTableRelation relation, boolean forward) {
        return helper.columnPairs(relation, forward).stream()
                .map(
                        pair ->
                                new ColumnPair(
                                        normalizeIdentifier(pair.from()),
                                        normalizeIdentifier(pair.to())))
                .collect(Collectors.toSet());
    }
}
