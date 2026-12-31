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

import static io.github.malonetalk.utils.SemanticUtils.normalizeIdentifier;

import io.github.malonetalk.enums.SqlColumnType;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.AuthorizedSqlBo;
import io.github.malonetalk.model.bo.DataPermissionScopeBo;
import io.github.malonetalk.model.bo.RoleDataScopeBo;
import io.github.malonetalk.model.bo.RowPolicyBo;
import io.github.malonetalk.model.bo.RowPolicyBo.Condition;
import io.github.malonetalk.model.bo.RowPolicyBo.Mode;
import io.github.malonetalk.model.bo.RowPolicyBo.Operator;
import io.github.malonetalk.model.bo.RowPolicyBo.Resolved;
import io.github.malonetalk.model.bo.RowPolicyBo.Source;
import io.github.malonetalk.model.dto.RoleDataScopeDto;
import io.github.malonetalk.model.po.RoleHiddenColumnPo;
import io.github.malonetalk.model.po.RoleTablePermissionPo;
import io.github.malonetalk.utils.JsonUtils;
import io.github.malonetalk.utils.Sha256Utils;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;

/** HTTP 条件、内部规则和持久化策略之间的双向转换，不接受原始 SQL。 */
@Component
@RequiredArgsConstructor
public class RowPermissionConverter {
    private final JsonUtils json;

    public RoleDataScopeBo scope(
            Integer roleId,
            Integer datasourceId,
            List<RoleTablePermissionPo> tables,
            List<RoleHiddenColumnPo> hidden,
            Map<String, Map<String, String>> columnTypes) {
        var policies = new TreeMap<String, RowPolicyBo>();
        for (var table : tables) {
            policies.merge(
                    table.getTableName(), read(table), (first, duplicate) -> RowPolicyBo.INVALID);
        }
        var names = List.copyOf(policies.keySet());
        var columns = new TreeMap<String, List<String>>();
        names.forEach(name -> columns.put(name, new ArrayList<>()));
        hidden.stream()
                .filter(item -> columns.containsKey(item.getTableName()))
                .forEach(item -> columns.get(item.getTableName()).add(item.getColumnName()));
        columns.values().forEach(list -> list.sort(String::compareTo));
        return RoleDataScopeBo.builder()
                .datasourceId(datasourceId)
                .tableNames(names)
                .hiddenColumns(columns)
                .rowPolicies(policies)
                .columnTypes(columnTypes)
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
            throw BusinessErrorBuilder.forType(ErrorType.ROW_POLICY_INTEGER_INVALID)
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

    /** 在授权事务内取得表和行策略的同一份记录。延迟解析只读本次快照，不再访问数据库。 */
    public DataPermissionScopeBo sqlScope(
            List<RoleTablePermissionPo> grants, Map<String, Set<String>> hidden) {
        var tables = new HashMap<String, String>();
        var policies = new HashMap<String, Supplier<RowPolicyBo>>();
        for (var grant : grants) {
            String key = normalizeIdentifier(grant.getTableName());
            tables.put(key, grant.getTableName());
            policies.merge(key, () -> read(grant), (first, duplicate) -> () -> RowPolicyBo.INVALID);
        }
        return new DataPermissionScopeBo(false, tables, hidden, policies);
    }

    private RowPolicyBo read(RoleTablePermissionPo row) {
        if (row.getConditionsJson() == null) return RowPolicyBo.INVALID;
        try {
            List<RoleDataScopeDto.Condition> conditions =
                    json.toObj(row.getConditionsJson(), new TypeReference<>() {});
            // 数据库中 ALL 也必须显式存储空数组，不能将缺失的条件当作全部行。
            if (conditions == null) return RowPolicyBo.INVALID;
            return fromRequest(new RoleDataScopeDto.RowPolicy(row.getScopeMode(), conditions));
        } catch (BusinessException invalid) {
            return RowPolicyBo.INVALID;
        }
    }

    public RoleTablePermissionPo toRow(
            Integer roleId, Integer datasourceId, String table, RowPolicyBo policy) {
        if (policy.mode() == Mode.INVALID) throw invalid(ErrorType.ROW_POLICY_UNAVAILABLE);
        var row = new RoleTablePermissionPo();
        row.setRoleId(roleId);
        row.setDatasourceId(datasourceId);
        row.setTableName(table);
        row.setScopeMode(policy.mode().name());
        row.setConditionsJson(json.toJson(policy.conditions()));
        return row;
    }

    /** 不复制主键和审计字段，缺失、损坏或重复的行规则会使整次复制回滚。 */
    public List<RoleTablePermissionPo> copyRows(
            Integer targetRoleId, List<RoleTablePermissionPo> tables) {
        record Key(Integer datasourceId, String name) {}
        var seen = new HashSet<Key>();
        var copies = new ArrayList<RoleTablePermissionPo>();
        for (var table : tables) {
            String name = table.getTableName();
            if (!seen.add(new Key(table.getDatasourceId(), normalizeIdentifier(name))))
                throw invalid(ErrorType.ROW_POLICY_UNAVAILABLE);
            copies.add(toRow(targetRoleId, table.getDatasourceId(), name, read(table)));
        }
        return copies;
    }

    private static BusinessException invalid(ErrorType type) {
        return BusinessErrorBuilder.forType(type).toException();
    }
}
