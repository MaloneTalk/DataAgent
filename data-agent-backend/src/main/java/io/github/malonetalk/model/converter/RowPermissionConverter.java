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
package io.github.malonetalk.model.converter;

import io.github.malonetalk.enums.SqlColumnType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.bo.RoleDataScopeBo;
import io.github.malonetalk.model.bo.RowPolicyBo;
import io.github.malonetalk.model.bo.RowPolicyBo.Condition;
import io.github.malonetalk.model.bo.RowPolicyBo.Mode;
import io.github.malonetalk.model.bo.RowPolicyBo.Operator;
import io.github.malonetalk.model.bo.RowPolicyBo.Resolved;
import io.github.malonetalk.model.bo.RowPolicyBo.Source;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.po.RoleHiddenColumnPo;
import io.github.malonetalk.model.po.RoleRowPermissionPo;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** HTTP 条件、内部规则和持久化明细之间的双向转换，不接受原始 SQL。 */
@Component
@RequiredArgsConstructor
public class RowPermissionConverter {
    private final JsonUtils json;

    public RoleDataScopeBo scope(
            Integer roleId,
            Integer datasourceId,
            List<RoleTablePermissionPo> tables,
            List<RoleHiddenColumnPo> hidden,
            List<RoleRowPermissionPo> rows) {
        var names = tables.stream().map(RoleTablePermissionPo::getTableName).sorted().toList();
        var columns = new TreeMap<String, List<String>>();
        names.forEach(name -> columns.put(name, new ArrayList<>()));
        hidden.stream()
                .filter(item -> columns.containsKey(item.getTableName()))
                .forEach(item -> columns.get(item.getTableName()).add(item.getColumnName()));
        columns.values().forEach(list -> list.sort(String::compareTo));
        var policies = fromRows(rows);
        policies.keySet().retainAll(columns.keySet());
        names.forEach(name -> policies.putIfAbsent(name, RowPolicyBo.INVALID));
        return RoleDataScopeBo.builder()
                .datasourceId(datasourceId)
                .tableNames(names)
                .hiddenColumns(columns)
                .rowPolicies(policies)
                .scopeVersion(hash(List.of(roleId, datasourceId, columns, policies)))
                .build();
    }

    /** 只摘要本次实际引用的范围，条件和集合顺序变化不影响重验。 */
    public String rowScopeHash(
            Integer datasourceId, Map<String, List<RowPolicyBo.Resolved>> applied) {
        if (applied.values().stream().allMatch(List::isEmpty)) return AuthorizedSqlBo.ALL_ROWS;
        var canonical = new TreeMap<String, List<String>>();
        applied.forEach(
                (name, conditions) ->
                        canonical.put(
                                name, conditions.stream().map(json::toJson).sorted().toList()));
        return hash(List.of(datasourceId, canonical));
    }

    private String hash(Object data) {
        return Sha256Utils.sha256Hex(json.toJson(data).getBytes(StandardCharsets.UTF_8));
    }

    public static RowPolicyBo fromRequest(RoleDataScopeDto.RowPolicy policy) {
        var conditions = Optional.ofNullable(policy.conditions()).orElse(List.of());
        if ("ALL".equals(policy.mode()) && conditions.isEmpty())
            return new RowPolicyBo(Mode.ALL, List.of());
        if (!"FILTERED".equals(policy.mode()) || conditions.isEmpty())
            throw invalid(ErrorType.ROW_POLICY_INVALID);
        if (conditions.size() > 64) throw invalid(ErrorType.ROW_POLICY_LIMIT_EXCEEDED);
        var parsed = new ArrayList<Condition>();
        for (var c : conditions) {
            if (c == null) throw invalid(ErrorType.ROW_POLICY_INVALID);
            parsed.add(
                    condition(
                            c.column(),
                            c.operator(),
                            c.source(),
                            Optional.ofNullable(c.values()).orElse(List.of())));
        }
        if (parsed.stream().mapToInt(c -> Math.max(1, c.values().size())).sum()
                > RowPolicyBo.MAX_PARAMETERS) throw invalid(ErrorType.ROW_POLICY_LIMIT_EXCEEDED);
        return new RowPolicyBo(Mode.FILTERED, List.copyOf(parsed));
    }

    private static Condition condition(
            String column, String operator, String source, List<String> values) {
        if (column == null || column.isBlank())
            throw invalid(ErrorType.ROW_POLICY_COLUMN_UNAVAILABLE);
        if (operator == null || source == null) throw invalid(ErrorType.ROW_POLICY_INVALID);
        Operator op;
        Source kind;
        try {
            op = Operator.valueOf(operator);
            kind = Source.valueOf(source);
        } catch (IllegalArgumentException ex) {
            throw invalid(ErrorType.ROW_POLICY_INVALID);
        }
        if (kind == Source.CURRENT_USER_ID) {
            if (op != Operator.EQ || !values.isEmpty()) throw invalid(ErrorType.ROW_POLICY_INVALID);
        } else {
            if (values.size() > 1000
                    || values.stream().anyMatch(v -> v != null && v.length() > 512))
                throw invalid(ErrorType.ROW_POLICY_LIMIT_EXCEEDED);
            if (values.isEmpty()
                    || op == Operator.EQ && values.size() != 1
                    || values.stream().anyMatch(v -> v == null || v.isBlank())
                    || new HashSet<>(values).size() != values.size())
                throw invalid(ErrorType.ROW_POLICY_VALUE_INVALID);
        }
        return new Condition(column, op, kind, values.stream().sorted().toList());
    }

    /** 保存与执行按相同物理类型解析，整数按数值去重并规范排序。 */
    public static List<?> fixedValues(Condition condition, SqlColumnType type) {
        if (type == SqlColumnType.TEXT) return condition.values();
        try {
            var values =
                    condition.values().stream().map(Long::valueOf).distinct().sorted().toList();
            if (values.size() != condition.values().size())
                throw invalid(ErrorType.ROW_POLICY_VALUE_INVALID);
            return values;
        } catch (NumberFormatException ex) {
            throw BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_VALUE_INVALID)
                    .cause(ex)
                    .toException();
        }
    }

    /** 动态值仅从服务端的当前身份取得，解析后的值供参数绑定和快照摘要共用。 */
    public static Resolved toResolved(Condition condition, SqlColumnType type, Integer userId) {
        List<?> values =
                condition.source() == Source.FIXED
                        ? fixedValues(condition, type)
                        : List.of(
                                Optional.ofNullable(userId)
                                        .filter(id -> id > 0)
                                        .orElseThrow(
                                                () -> invalid(ErrorType.ROW_IDENTITY_UNAVAILABLE)));
        return new Resolved(
                condition.column(), condition.operator(), condition.source(), type, values);
    }

    public static Map<String, RowPolicyBo> fromRows(List<RoleRowPermissionPo> rows) {
        Map<String, RowPolicyBo> policies = new TreeMap<>();
        rows.stream()
                .collect(Collectors.groupingBy(RoleRowPermissionPo::getTableName))
                .forEach(
                        (table, items) -> {
                            try {
                                policies.put(table, read(items));
                            } catch (BusinessException invalid) {
                                // 损坏的授权仅阻止对应表的使用，允许授权管理员显式修复或撤销。
                                policies.put(table, RowPolicyBo.INVALID);
                            }
                        });
        return policies;
    }

    /** ALL 必须显式且唯一。丢失一整组 AND 条件同样会放宽范围，因此每行都要核对总数。 */
    private static RowPolicyBo read(List<RoleRowPermissionPo> rows) {
        if (rows.size() > RowPolicyBo.MAX_PARAMETERS
                || rows.stream().anyMatch(r -> !Objects.equals(r.getExpectedRows(), rows.size())))
            throw unavailable();
        var first = rows.get(0);
        if ("ALL".equals(first.getScopeMode())) {
            if (rows.size() != 1
                    || first.getConditionNo() != null
                    || first.getColumnName() != null
                    || first.getOperatorCode() != null
                    || first.getValueSource() != null
                    || first.getValueText() != null) throw unavailable();
            return new RowPolicyBo(Mode.ALL, List.of());
        }
        var groups = new TreeMap<Integer, List<RoleRowPermissionPo>>();
        for (var row : rows) {
            if (!"FILTERED".equals(row.getScopeMode()) || row.getConditionNo() == null)
                throw unavailable();
            groups.computeIfAbsent(row.getConditionNo(), key -> new ArrayList<>()).add(row);
        }
        var conditions = new ArrayList<Condition>();
        for (var entry : groups.entrySet()) {
            if (entry.getKey() != conditions.size() + 1 || entry.getKey() > 64) throw unavailable();
            var group = entry.getValue();
            var head = group.get(0);
            if (group.stream()
                    .anyMatch(
                            row ->
                                    !Objects.equals(row.getColumnName(), head.getColumnName())
                                            || !Objects.equals(
                                                    row.getOperatorCode(), head.getOperatorCode())
                                            || !Objects.equals(
                                                    row.getValueSource(), head.getValueSource())))
                throw unavailable();
            var values = group.stream().map(RoleRowPermissionPo::getValueText).toList();
            if ("CURRENT_USER_ID".equals(head.getValueSource())) {
                if (group.size() != 1 || head.getValueText() != null) throw unavailable();
                values = List.of();
            }
            conditions.add(
                    condition(
                            head.getColumnName(),
                            head.getOperatorCode(),
                            head.getValueSource(),
                            values));
        }
        return new RowPolicyBo(Mode.FILTERED, List.copyOf(conditions));
    }

    public static List<RoleRowPermissionPo> toRows(
            Integer roleId, Integer datasourceId, String table, RowPolicyBo policy) {
        if (policy.mode() == Mode.INVALID) throw unavailable();
        var rows = new ArrayList<RoleRowPermissionPo>();
        if (policy.mode() == Mode.ALL) rows.add(new RoleRowPermissionPo());
        int number = 0;
        for (var c : policy.conditions()) {
            number++;
            for (int i = 0; i < Math.max(c.values().size(), 1); i++) {
                var row = new RoleRowPermissionPo();
                row.setConditionNo(number);
                row.setColumnName(c.column());
                row.setOperatorCode(c.operator().name());
                row.setValueSource(c.source().name());
                if (c.source() == Source.FIXED) row.setValueText(c.values().get(i));
                rows.add(row);
            }
        }
        for (var row : rows) {
            row.setRoleId(roleId);
            row.setDatasourceId(datasourceId);
            row.setTableName(table);
            row.setScopeMode(policy.mode().name());
            row.setExpectedRows(rows.size());
        }
        return rows;
    }

    /** 复制角色时按数据源重新组装完整明细，不带入源记录的主键和审计信息。 */
    public static List<RoleRowPermissionPo> copyRows(
            Integer targetRoleId,
            List<RoleTablePermissionPo> tables,
            List<RoleRowPermissionPo> rows) {
        var policies =
                rows.stream()
                        .collect(
                                Collectors.groupingBy(
                                        RoleRowPermissionPo::getDatasourceId,
                                        Collectors.collectingAndThen(
                                                Collectors.toList(),
                                                RowPermissionConverter::fromRows)));
        var copies = new ArrayList<RoleRowPermissionPo>();
        for (var table : tables) {
            var id = table.getDatasourceId();
            var name = table.getTableName();
            var policy =
                    policies.getOrDefault(id, Map.of()).getOrDefault(name, RowPolicyBo.INVALID);
            copies.addAll(toRows(targetRoleId, id, name, policy));
        }
        return copies;
    }

    private static BusinessException unavailable() {
        return invalid(ErrorType.ROW_POLICY_UNAVAILABLE);
    }

    private static BusinessException invalid(ErrorType type) {
        return BusinessErrorBuilder.forType(type).toException();
    }
}
