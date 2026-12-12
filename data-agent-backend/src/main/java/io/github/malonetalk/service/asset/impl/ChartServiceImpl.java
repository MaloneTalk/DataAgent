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

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.Msg;
import io.github.malonetalk.helper.asset.ChartValidationHelper;
import io.github.malonetalk.model.bo.ChartPayloadBo;
import io.github.malonetalk.model.bo.ChartSpecBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.converter.ChartConverter;
import io.github.malonetalk.service.asset.ChartService;
import io.github.malonetalk.service.asset.QueryResultService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ChartServiceImpl implements ChartService {
    private final QueryResultService results;
    private final ChartValidationHelper policy;
    private final ChartConverter converter;
    private final ObjectMapper objectMapper;

    @Override
    public ChartPayloadBo generate(
            String resultId, ChartSpecBo spec, List<Msg> messages, ToolCallContext context) {
        policy.validateSpec(resultId, spec);
        var snapshot = results.resolve(resultId, messages, context);
        policy.validateData(spec, snapshot.result());
        return converter.toPayload(UUID.randomUUID().toString(), resultId, spec, snapshot.result());
    }

    @Override
    public ChartPayloadBo resolve(String resultId, List<Msg> messages, ToolCallContext context) {
        var block = results.find(resultId, ChartPayloadBo.METADATA_KEY, messages);
        var chart =
                objectMapper.convertValue(
                        block.getMetadata().get(ChartPayloadBo.METADATA_KEY), ChartPayloadBo.class);
        // Revalidate the source and current permissions before reusing a saved chart.
        return generate(chart.sourceResultId(), chart.spec(), messages, context).toBuilder()
                .resultId(chart.resultId())
                .build();
    }
}
