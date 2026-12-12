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
package io.github.malonetalk.service.asset.impl;

import io.agentscope.core.message.Msg;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.helper.asset.ChartValidationHelper;
import io.github.malonetalk.helper.asset.ToolResultHistory;
import io.github.malonetalk.infrastructure.result.ChartSnapshotFileStore;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChartSnapshotBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.converter.ChartConverter;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import io.github.malonetalk.service.asset.ChartService;
import io.github.malonetalk.service.asset.QueryResultService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ChartServiceImpl implements ChartService {
    private final QueryResultService results;
    private final ChartValidationHelper policy;
    private final ChartConverter converter;
    private final ChartSnapshotFileStore files;
    private final ResultSnapshotProperties properties;

    @Override
    public ChartPayloadBo generate(
            String resultId, ChartSpecBo spec, List<Msg> messages, ToolCallContext context) {
        policy.validateSpec(resultId, spec);
        var snapshot = results.resolve(resultId, messages, context);
        var chart = payload(UUID.randomUUID().toString(), spec, snapshot);
        files.save(
                ChartSnapshotBo.builder()
                        .resultId(chart.resultId())
                        .sourceResultId(resultId)
                        .spec(spec)
                        .userId(context.userId())
                        .sessionId(context.sessionId())
                        .expiresAt(expiry(snapshot))
                        .build());
        return chart;
    }

    @Override
    public ChartPayloadBo resolve(String resultId, List<Msg> messages, ToolCallContext context) {
        var stored = files.find(resultId);
        if (stored.isPresent()) {
            var chart = stored.orElseThrow();
            requireOwned(chart, context);
            return restore(
                    chart.resultId(), chart.sourceResultId(), chart.spec(), messages, context);
        }
        return resolveLegacy(resultId, messages, context);
    }

    /** 旧图表只沿用规格与来源，丢弃历史内联数据，展示前重新授权并读取来源快照。 */
    private ChartPayloadBo resolveLegacy(
            String resultId, List<Msg> messages, ToolCallContext context) {
        var block =
                ToolResultHistory.find(
                        resultId, ChartPayloadBo.METADATA_KEY, messages, Set.of("generate_chart"));
        var reference = (Map<?, ?>) block.getMetadata().get(ChartPayloadBo.METADATA_KEY);
        if (Boolean.TRUE.equals(reference.get("storedExternally")))
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
        try {
            var chart = converter.toDescription(reference);
            return restore(
                    chart.resultId(), chart.sourceResultId(), chart.spec(), messages, context);
        } catch (IllegalArgumentException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE)
                    .cause(exception)
                    .toException();
        }
    }

    private ChartPayloadBo restore(
            String chartId,
            String sourceResultId,
            ChartSpecBo spec,
            List<Msg> messages,
            ToolCallContext context) {
        policy.validateSpec(sourceResultId, spec);
        return payload(chartId, spec, results.resolve(sourceResultId, messages, context));
    }

    /** 数据上限和序列化大小均在发布描述前校验；恢复展示时也遵循同一规则。 */
    private ChartPayloadBo payload(String chartId, ChartSpecBo spec, QuerySnapshotBo snapshot) {
        policy.validateData(spec, snapshot.result());
        var chart = converter.toPayload(chartId, snapshot.resultId(), spec, snapshot.result());
        policy.validatePayload(converter.toMetadata(chart));
        return chart;
    }

    private void requireOwned(ChartSnapshotBo chart, ToolCallContext context) {
        if (chart.userId() != context.userId() || !chart.sessionId().equals(context.sessionId()))
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).toException();
        if (!chart.expiresAt().isAfter(LocalDateTime.now()))
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
    }

    /** 图表有效期不能延长来源快照的有效期，旧版无有效期来源使用当前配置上限。 */
    private LocalDateTime expiry(QuerySnapshotBo source) {
        LocalDateTime configured = LocalDateTime.now().plusHours(properties.getTtlHours());
        return Optional.ofNullable(source.expiresAt())
                .map(LocalDateTime::parse)
                .filter(value -> value.isBefore(configured))
                .orElse(configured);
    }
}
