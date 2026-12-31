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

import io.github.malonetalk.model.bo.SessionDatasourceBinding;
import io.github.malonetalk.model.bo.SessionInfo;
import io.github.malonetalk.model.bo.SessionSummaryBo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 将会话摘要与已加载的数据源绑定组装为列表模型；不负责筛选用户可见范围。 */
@Component
public class SessionSummaryConverter {
    /** 按摘要原顺序生成列表，并以会话 ID 匹配绑定；缺少标题时保留原有 ID 前缀回退。 */
    public List<SessionInfo> toSessionList(
            List<SessionSummaryBo> summaries, List<SessionDatasourceBinding> datasourceBindings) {
        Map<String, List<SessionInfo.Datasource>> bindings = groupBindings(datasourceBindings);
        return summaries.stream()
                .map(
                        summary ->
                                toSession(
                                        summary,
                                        bindings.getOrDefault(summary.sessionId(), List.of())))
                .toList();
    }

    private Map<String, List<SessionInfo.Datasource>> groupBindings(
            List<SessionDatasourceBinding> rows) {
        Map<String, List<SessionInfo.Datasource>> bindings = new HashMap<>();
        for (SessionDatasourceBinding row : rows) {
            bindings.computeIfAbsent(row.getSessionId(), key -> new ArrayList<>())
                    .add(
                            new SessionInfo.Datasource(
                                    row.getDatasourceId(), row.getDatasourceName()));
        }
        return bindings;
    }

    private SessionInfo toSession(
            SessionSummaryBo summary, List<SessionInfo.Datasource> datasources) {
        String sessionId = summary.sessionId();
        String title =
                Optional.ofNullable(summary.title())
                        .filter(StringUtils::hasText)
                        .orElse(sessionId.substring(0, Math.min(sessionId.length(), 20)));
        return new SessionInfo(
                sessionId,
                title,
                summary.createdAt(),
                summary.lastActiveAt(),
                summary.modelConfigId(),
                summary.modelName(),
                datasources);
    }
}
