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
package io.github.malonetalk.service.session.impl;

import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.session.Session;
import io.agentscope.core.session.mysql.MysqlSession;
import io.agentscope.core.state.SessionKey;
import io.agentscope.core.state.SimpleSessionKey;
import io.github.malonetalk.helper.session.SessionIdHelper;
import io.github.malonetalk.mapper.UserSessionMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.SessionInfo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.bo.TurnItem;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.SessionHistoryConverter;
import io.github.malonetalk.model.converter.SessionSummaryConverter;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.model.ModelConfigService;
import io.github.malonetalk.service.permission.SessionOwnershipService;
import io.github.malonetalk.service.provenance.AnswerProvenanceService;
import io.github.malonetalk.service.session.SessionChartService;
import io.github.malonetalk.service.session.SessionDatasourceService;
import io.github.malonetalk.service.session.SessionService;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements SessionService {

    private final javax.sql.DataSource dataSource;
    private final SessionDatasourceService sessionDatasourceService;
    private final UserSessionMapper userSessionMapper;
    private final SessionOwnershipService ownership;
    private final MetricClarificationService metricClarification;
    private final AnswerProvenanceService answerProvenanceService;
    private final SessionHistoryConverter sessionHistoryConverter;
    private final SessionSummaryConverter sessionSummaryConverter;
    private final SessionChartService charts;
    private final ModelConfigService modelConfigService;

    @Getter(lazy = true)
    private final MysqlSession session =
            new MysqlSession(dataSource, currentDatabaseName(), "agentscope_sessions", false);

    private String currentDatabaseName() {
        try (Connection conn = dataSource.getConnection()) {
            return conn.getCatalog();
        } catch (SQLException e) {
            throw new IllegalStateException("无法获取当前数据库名", e);
        }
    }

    @Override
    public String createAgentScopeSession(int userId, Integer modelConfigId) {
        return createSession(userId, SessionIdHelper.AGENT_SCOPE, null, modelConfigId);
    }

    /** 创建会话：先校验模型对当前用户可用，再按 Agent 类型生成前缀化 ID 并登记归属。 */
    @Override
    public String createSession(
            int userId, String agentCode, String externalSessionId, Integer modelConfigId) {
        modelConfigService.requireUsableConfig(userId, modelConfigId);
        String base = SessionIdHelper.buildSessionId(agentCode, userId, externalSessionId);
        String sessionId = base;
        for (int i = 0; i < 5; i++) {
            if (userSessionMapper.insertIgnore(userId, sessionId, modelConfigId) > 0) {
                return sessionId;
            }
            sessionId = base + "_" + System.currentTimeMillis() + "_" + collisionToken();
        }
        throw new IllegalStateException("Failed to allocate unique session id: " + base);
    }

    @Override
    public Integer getSessionModelConfigId(String sessionId) {
        return userSessionMapper.selectModelConfigId(sessionId);
    }

    private static String collisionToken() {
        return Integer.toHexString(ThreadLocalRandom.current().nextInt(0x10000));
    }

    @Override
    public List<Msg> getSessionDebug(String sessionId, AccessScope scope) {
        ownership.requireOwnership(scope, sessionId);
        return loadMessages(sessionId);
    }

    @Override
    public List<TurnItem> getSessionHistory(
            String sessionId, AccessScope scope, UserContextBo viewer) {
        ownership.requireOwnership(scope, sessionId);
        var messages = loadMessages(sessionId);
        var context =
                ToolCallContext.builder()
                        .sessionId(sessionId)
                        // READ_ALL 可查看会话轨迹，但不能借用原所有者身份读取快照数据。
                        .userId(viewer.userId())
                        .datasourceIds(sessionDatasourceService.findDatasourceIds(sessionId))
                        .build();
        return charts.hydrate(sessionHistoryConverter.toTurns(messages), messages, context);
    }

    private List<Msg> loadMessages(String sessionId) {
        Session session = getSession();
        if (!session.exists(SimpleSessionKey.of(sessionId))) {
            return Collections.emptyList();
        }
        return session.getList(SimpleSessionKey.of(sessionId), "memory_messages", Msg.class);
    }

    @Override
    public Optional<String> getLatestUserMessageId(String sessionId) {
        List<Msg> messages = loadMessages(sessionId);
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).getRole() == MsgRole.USER)
                return Optional.ofNullable(messages.get(i).getId());
        }
        return Optional.empty();
    }

    @Override
    public void recordActivity(String sessionId, Optional<String> userInput) {
        String title = userInput.filter(StringUtils::hasText).map(String::strip).orElse("");
        int end =
                title.offsetByCodePoints(0, Math.min(30, title.codePointCount(0, title.length())));
        userSessionMapper.updateActivity(sessionId, title.substring(0, end));
    }

    @Transactional
    @Override
    public void clearSession(String sessionId, AccessScope scope) {
        ownership.requireOwnership(scope, sessionId);
        doClearSession(sessionId);
    }

    private void doClearSession(String sessionId) {
        metricClarification.clearSession(sessionId);
        getSession().delete(SimpleSessionKey.of(sessionId));
        answerProvenanceService.deleteSession(sessionId);
        sessionDatasourceService.deleteBySessionId(sessionId);
        userSessionMapper.deleteBySessionId(sessionId);
    }

    /** 清空全部会话；调用入口要求 analysis:session:delete-all。 */
    @Transactional
    @Override
    public void clearAllSessions() {
        MysqlSession session = getSession();
        Set<SessionKey> keys = session.listSessionKeys();
        if (keys != null) {
            for (SessionKey key : keys) {
                doClearSession(key.toIdentifier());
            }
        }
    }

    /**
     * 列出会话列表。
     *
     * @param scope 显式指定全量或单用户可见范围
     */
    @Override
    public List<SessionInfo> listSessions(AccessScope scope) {
        var summaries = userSessionMapper.selectSummaries(scope.userId().orElse(null));
        if (summaries.isEmpty()) return List.of();

        var bindings =
                sessionDatasourceService.listBindingsWithDatasourceName(
                        summaries.stream().map(summary -> summary.sessionId()).toList());
        return sessionSummaryConverter.toSessionList(summaries, bindings);
    }
}
