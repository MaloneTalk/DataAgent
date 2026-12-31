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

import io.github.malonetalk.model.bo.JoinPathPresentationBo;
import io.github.malonetalk.model.bo.JoinPathResultBo;
import io.github.malonetalk.model.bo.JoinPathResultBo.Candidate;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinPolicyStatus;
import io.github.malonetalk.model.bo.JoinPathResultBo.JoinStep;
import io.github.malonetalk.model.bo.JoinPathResultBo.LookupStatus;
import io.github.malonetalk.model.bo.JoinPathResultBo.TableContext;
import io.github.malonetalk.model.po.TableInfo;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class JoinPathConverter {

    public JoinPathResultBo toResult(JoinPathPresentationBo presentation) {
        var base = presentation.base();
        var targets = presentation.targets();
        var tables = presentation.tables();
        var result = presentation.result();
        return JoinPathResultBo.builder()
                .status(
                        result.plans().isEmpty()
                                ? LookupStatus.NOT_FOUND_WITHIN_LIMITS
                                : LookupStatus.FOUND)
                .baseTable(base.getTableName())
                .targetTables(targets.stream().map(id -> tables.get(id).getTableName()).toList())
                .candidates(
                        result.plans().stream()
                                .map(
                                        plan ->
                                                toCandidate(
                                                        base,
                                                        targets,
                                                        tables,
                                                        presentation.problems(),
                                                        plan))
                                .toList())
                .maxHops(presentation.maxHops())
                .truncated(result.truncated())
                .build();
    }

    private Candidate toCandidate(
            TableInfo base,
            Set<Integer> targets,
            Map<Integer, TableInfo> tables,
            Map<JoinStep, List<String>> problems,
            List<JoinStep> plan) {
        Set<Integer> ids = new LinkedHashSet<>();
        ids.add(base.getId());
        plan.forEach(step -> ids.add(step.toTableId()));
        var warnings =
                plan.stream().flatMap(step -> problems.get(step).stream()).distinct().toList();
        return Candidate.builder()
                .tables(ids.stream().map(tables::get).map(this::toTable).toList())
                .intermediateTables(
                        ids.stream()
                                .filter(id -> !id.equals(base.getId()) && !targets.contains(id))
                                .map(id -> tables.get(id).getTableName())
                                .toList())
                .joins(plan)
                .joinPolicyStatus(
                        warnings.isEmpty() ? JoinPolicyStatus.ALLOWED : JoinPolicyStatus.BLOCKED)
                .warnings(warnings)
                .build();
    }

    private TableContext toTable(TableInfo table) {
        return TableContext.builder()
                .id(table.getId())
                .name(table.getTableName())
                .objectType(table.getObjectType())
                .description(table.getTableDescription())
                .dataGranularity(table.getDataGranularity())
                .build();
    }
}
