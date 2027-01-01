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
package io.github.malonetalk.service.cli.impl;

import io.github.malonetalk.annotation.RequirePermission;
import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.asset.TableExportService;
import io.github.malonetalk.service.cli.AgentResultExportService;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.utils.LogValueUtils;
import java.io.OutputStream;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class AgentResultExportServiceImpl implements AgentResultExportService {
    private final AgentToolContextBuilder contexts;
    private final MetricClarificationService clarification;
    private final TableExportService exports;

    @Override
    @RequirePermission(
            value = PermissionEnum.ASSET_EXPORT_CREATE,
            userId = "#user.userId()",
            secondFactorSensitive = true)
    public void exportCsv(
            UserContextBo user,
            Optional<String> externalSessionId,
            String resultId,
            OutputStream output) {
        long startedAt = System.nanoTime();
        var context = contexts.build(user, externalSessionId);
        clarification.requireResolved(context);
        int rowCount = exports.streamCsv(context, resultId, output);
        log.info(
                "operation=agent.result.export outcome=completed userId={} sessionId={} resultId={}"
                        + " rowCount={} durationMs={}",
                LogValueUtils.identifier(user.userId()),
                LogValueUtils.identifier(context.sessionId()),
                LogValueUtils.identifier(resultId),
                rowCount,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
    }
}
