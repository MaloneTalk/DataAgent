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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.JoinPathResultBo.ColumnPair;
import io.github.malonetalk.model.converter.RelationColumnConverter;
import io.github.malonetalk.model.po.LogicalTableRelation;
import java.util.List;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 共用的关系可见性和字段配对能力；只使用传入权限快照及关系定义，不执行持久化。 */
@Component
@RequiredArgsConstructor
public class LogicalTableRelationHelper {
    private final RelationColumnConverter columns;

    /**
     * 检查关系两端表及全部配对列是否可见。历史列定义无法解析时，仅保留全量权限用户的可见性。
     */
    public boolean isVisible(DataPermissionScopeBo scope, LogicalTableRelation relation) {
        if (!scope.canTable(relation.getSourceTableName())
                || !scope.canTable(relation.getTargetTableName())) return false;
        try {
            return scope.canColumns(
                            relation.getSourceTableName(),
                            columns.fromJson(
                                    relation.getSourceColumnNamesJson(), "sourceColumnNames"))
                    && scope.canColumns(
                            relation.getTargetTableName(),
                            columns.fromJson(
                                    relation.getTargetColumnNamesJson(), "targetColumnNames"));
        } catch (BusinessException e) {
            // 列定义无法解析时不能证明受限用户拥有访问权限。
            return scope.unrestricted();
        }
    }

    /** 按存储顺序生成字段配对，反向遍历时交换两端；两端列数不一致时抛出参数异常。 */
    public List<ColumnPair> columnPairs(LogicalTableRelation relation, boolean forward) {
        var source = columns.fromJson(relation.getSourceColumnNamesJson(), "sourceColumnNames");
        var target = columns.fromJson(relation.getTargetColumnNamesJson(), "targetColumnNames");
        if (source.size() != target.size()) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("源列与目标列数量必须一致。")
                    .toException();
        }
        return IntStream.range(0, source.size())
                .mapToObj(
                        i ->
                                forward
                                        ? new ColumnPair(source.get(i), target.get(i))
                                        : new ColumnPair(target.get(i), source.get(i)))
                .toList();
    }
}
