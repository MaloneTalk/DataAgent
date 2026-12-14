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
package io.github.malonetalk.agent.impl;

import io.github.malonetalk.agent.AgentSqlExportService;
import io.github.malonetalk.agent.tools.AgentToolContextBuilder;
import io.github.malonetalk.agent.tools.SqlQueryGuard;
import io.github.malonetalk.model.bo.SqlExportPreparationBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.service.sql.SqlExportService;
import java.io.OutputStream;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AgentSqlExportServiceImpl implements AgentSqlExportService {
    private final AgentToolContextBuilder contexts;
    private final SqlQueryGuard queryGuard;
    private final SqlExportService exportService;

    @Override
    public SqlExportPreparationBo prepare(
            UserContextBo user,
            Optional<String> externalSessionId,
            Integer datasourceId,
            String sql) {
        var context = contexts.build(user, externalSessionId);
        return new SqlExportPreparationBo(context, queryGuard.prepare(context, datasourceId, sql));
    }

    @Override
    public void stream(SqlExportPreparationBo prepared, OutputStream output) {
        exportService.stream(prepared.query(), prepared.context(), output);
    }
}
