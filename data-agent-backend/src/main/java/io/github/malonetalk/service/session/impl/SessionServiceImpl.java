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
package io.github.malonetalk.service.session.impl;

import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.session.Session;
import io.agentscope.core.session.mysql.MysqlSession;
import io.agentscope.core.state.SessionKey;
import io.agentscope.core.state.SimpleSessionKey;
import io.github.malonetalk.helper.session.SessionHistoryHelper;
import io.github.malonetalk.helper.session.SessionIdHelper;
import io.github.malonetalk.mapper.UserSessionMapper;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.SessionDatasourceBinding;
import io.github.malonetalk.model.bo.SessionInfo;
import io.github.malonetalk.model.bo.TurnItem;
import io.github.malonetalk.service.metric.MetricClarificationService;
import io.github.malonetalk.service.provenance.AnswerProvenanceService;
import io.github.malonetalk.service.session.SessionDatasourceService;
import io.github.malonetalk.service.session.SessionOwnershipService;
import io.github.malonetalk.service.session.SessionService;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private final SessionHistoryHelper sessionHistoryConverter;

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
    public String createAgentScopeSession(int userId) {
        return createSession(userId, SessionIdHelper.AGENT_SCOPE, null);
    }

    /** 创建会话：按 Agent 类型生成前缀化 ID，并登记用户归属。 */
    @Override
    public String createSession(int userId, String agentCode, String externalSessionId) {
        String base = SessionIdHelper.buildSessionId(agentCode, userId, externalSessionId);
        String sessionId = base;
        for (int i = 0; i < 5; i++) {
            if (userSessionMapper.insertIgnore(userId, sessionId) > 0) {
                return sessionId;
            }
            sessionId = base + "_" + System.currentTimeMillis() + "_" + collisionToken();
        }
        throw new IllegalStateException("Failed to allocate unique session id: " + base);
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
    public List<TurnItem> getSessionHistory(String sessionId, AccessScope scope) {
        ownership.requireOwnership(scope, sessionId);
        return sessionHistoryConverter.convert(loadMessages(sessionId));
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

        Map<String, List<SessionInfo.Datasource>> bindings = new HashMap<>();
        for (SessionDatasourceBinding row :
                sessionDatasourceService.listBindingsWithDatasourceName(
                        summaries.stream().map(summary -> summary.sessionId()).toList())) {
            bindings.computeIfAbsent(row.getSessionId(), key -> new ArrayList<>())
                    .add(
                            new SessionInfo.Datasource(
                                    row.getDatasourceId(), row.getDatasourceName()));
        }

        return summaries.stream()
                .map(
                        summary -> {
                            String sid = summary.sessionId();
                            String title =
                                    Optional.ofNullable(summary.title())
                                            .filter(StringUtils::hasText)
                                            .orElse(sid.substring(0, Math.min(sid.length(), 20)));
                            return new SessionInfo(
                                    sid,
                                    title,
                                    summary.createdAt(),
                                    summary.lastActiveAt(),
                                    bindings.getOrDefault(sid, List.of()));
                        })
                .toList();
    }
}
