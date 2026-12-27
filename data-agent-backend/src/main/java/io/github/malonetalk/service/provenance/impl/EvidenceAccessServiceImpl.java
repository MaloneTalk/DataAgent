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
package io.github.malonetalk.service.provenance.impl;

import io.github.malonetalk.enums.PermissionEnum;
import io.github.malonetalk.exception.BusinessException;
import io.github.malonetalk.model.bo.AccessScope;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.DataEvidenceBo;
import io.github.malonetalk.model.bo.AnswerProvenanceBo.MetricUse;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.UserContextBo;
import io.github.malonetalk.model.converter.AnswerProvenanceConverter;
import io.github.malonetalk.model.converter.MetricChoiceConverter;
import io.github.malonetalk.model.po.AnswerProvenancePo;
import io.github.malonetalk.service.asset.ResultAccessService;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import io.github.malonetalk.service.metric.MetricDefinitionService;
import io.github.malonetalk.service.permission.DataPermissionService;
import io.github.malonetalk.service.permission.PermissionService;
import io.github.malonetalk.service.provenance.EvidenceAccessService;
import io.github.malonetalk.utils.LogValueUtils;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 生成和读取证据共用来源权限检查。所有缓存均限定在一次保存或一次分页请求内。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EvidenceAccessServiceImpl implements EvidenceAccessService {
    private final ResultSnapshotService snapshots;
    private final ResultAccessService access;
    private final PermissionService permissions;
    private final DataPermissionService dataPermissions;
    private final MetricDefinitionService definitions;
    private final MetricChoiceConverter choices;
    private final AnswerProvenanceConverter converter;

    @Override
    public Map<String, QuerySnapshotBo> authorizedSnapshots(
            String sessionId, int userId, Collection<String> resultIds) {
        if (resultIds.isEmpty()) return Map.of();
        var checks = forUser(userId);
        Map<String, QuerySnapshotBo> authorized = new HashMap<>();
        for (String id : resultIds)
            checks.snapshot(sessionId, id).ifPresent(snapshot -> authorized.put(id, snapshot));
        return authorized;
    }

    @Override
    public List<DataEvidenceBo> visibleDetails(
            List<AnswerProvenancePo> records, AccessScope scope) {
        if (records.isEmpty()) return List.of();
        // 全量审计范围仅由超级管理员入口授予；本人范围逐条重验，未核实的详情不返回。
        var page =
                records.stream().flatMap(record -> converter.toEvidence(record).stream()).toList();
        if (scope.userId().isEmpty()) return page;
        var checks = forUser(scope.userId().orElseThrow());
        var checked = page.stream().map(checks::checkSources).toList();
        var visible = checks.visibleVersions(checked);
        return checked.stream()
                .map(
                        row ->
                                row.required().filter(visible::containsAll).isPresent()
                                        ? row.record()
                                        : converter.restricted(row.record()))
                .toList();
    }

    /** 来源不可信时拒绝整条记录。空集合表示已核实来源且未使用指标。 */
    private record Checked(DataEvidenceBo record, Optional<Set<Version>> required) {}

    private Request forUser(int userId) {
        var user = permissions.user(userId);
        var sources = dataPermissions.accessibleDatasourceIds(user);
        return new Request(user, sources, access.evidenceAuthorizer(user, sources));
    }

    private record Version(Integer datasourceId, String key, String hash) {
        static Version from(MetricUse metric) {
            return new Version(metric.datasourceId(), metric.rootKey(), metric.definitionHash());
        }
    }

    private record Reference(String sessionId, String resultId) {}

    private record SqlSource(String original, String executed, String filteredResultId) {}

    @RequiredArgsConstructor
    private final class Request {
        private final UserContextBo user;
        private final Set<Integer> sources;
        private final Consumer<QuerySnapshotBo> authorize;
        private final Map<Reference, Optional<QuerySnapshotBo>> checked = new HashMap<>();

        Optional<QuerySnapshotBo> snapshot(String sessionId, String resultId) {
            if (resultId == null || resultId.isBlank()) return Optional.empty();
            return checked.computeIfAbsent(new Reference(sessionId, resultId), this::load);
        }

        private Optional<QuerySnapshotBo> load(Reference ref) {
            try {
                var stored =
                        snapshots.requireAccessible(
                                ref.sessionId(),
                                ref.resultId(),
                                AccessScope.ownedBy(user.userId()));
                var snapshot = snapshots.describe(stored);
                authorize.accept(snapshot);
                return Optional.of(snapshot);
            } catch (BusinessException exception) {
                switch (exception.getErrorCode()) {
                    case RESOURCE_NOT_FOUND,
                            FORBIDDEN,
                            UNAUTHORIZED,
                            BAD_REQUEST,
                            SQL_SUBQUERY_ALIAS_REQUIRED,
                            ROW_POLICY_LIMIT_EXCEEDED,
                            ROW_SCOPE_CHANGED,
                            ROW_POLICY_UNAVAILABLE,
                            ROW_IDENTITY_UNAVAILABLE,
                            SQL_NOT_ALLOWED,
                            SQL_SYNTAX_UNSUPPORTED,
                            UNSUPPORTED_DATASOURCE_TYPE -> {
                        log.warn(
                                "Execution evidence unavailable: userId={}, sessionId={},"
                                        + " resultId={}, reason={}",
                                LogValueUtils.identifier(user.userId()),
                                LogValueUtils.identifier(ref.sessionId()),
                                LogValueUtils.identifier(ref.resultId()),
                                exception.getErrorCode());
                        return Optional.empty();
                    }
                    default -> throw exception;
                }
            }
        }

        /** 表列血缘和警告按回答合并，无法可靠拆分，任一来源不能验证时整条回答只展示状态。 */
        Checked checkSources(DataEvidenceBo record) {
            var evidence = record.evidence();
            var denied = new Checked(record, Optional.empty());
            if (evidence.datasources().isEmpty() && !evidence.tables().isEmpty()) return denied;

            Set<SqlSource> verified = new HashSet<>();
            // 历史导出和 Python 记录可能未保存口径。授权后从私有快照补齐版本，不信任空引用列表。
            Set<Version> required = new HashSet<>();
            evidence.metricReferences().stream().map(Version::from).forEach(required::add);
            for (var source : evidence.datasources()) {
                var stored =
                        snapshot(record.sessionId(), source.resultId())
                                .filter(
                                        s ->
                                                Objects.equals(
                                                        source.id(), s.source().datasourceId()));
                if (stored.isEmpty()) return denied;
                var query = stored.get();
                if (query.source().executedSql() != null) {
                    // 行权限查询按已重验的快照 ID 和业务 SQL 配对；其他查询仍核对原文和执行 SQL。
                    boolean filtered = query.source().rowFiltered();
                    verified.add(
                            new SqlSource(
                                    query.originalSql(),
                                    filtered ? null : query.source().executedSql(),
                                    filtered ? query.resultId() : null));
                }
                query.metricReferences().stream().map(Version::from).forEach(required::add);
            }
            // 同一回答可能合并多次查询，每条成功记录都必须能对应到已授权的快照。
            for (var sql : evidence.sqlExecutions()) {
                if ("SUCCESS".equals(sql.status())) {
                    if (!verified.contains(
                            new SqlSource(sql.sql(), sql.executedSql(), sql.filteredResultId())))
                        return denied;
                } else if (sql.sql() != null
                        || sql.executedSql() != null
                        || sql.filteredResultId() != null) return denied;
            }
            for (var python : evidence.pythonExecutions()) {
                var stored = snapshot(record.sessionId(), python.resultId());
                if (stored.isEmpty()) return denied;
                stored.get().metricReferences().stream().map(Version::from).forEach(required::add);
            }
            return new Checked(record, Optional.of(required));
        }

        /** 同一页按数据源去重、批量授权根口径。缺少来源或版本的旧记录不能仅凭同名 key 获得授权。 */
        Set<Version> visibleVersions(List<Checked> page) {
            var groups =
                    page.stream()
                            .flatMap(row -> row.required().stream())
                            .flatMap(Set::stream)
                            .filter(
                                    m ->
                                            m.datasourceId() != null
                                                    && sources.contains(m.datasourceId())
                                                    && m.key() != null)
                            .collect(
                                    Collectors.groupingBy(
                                            Version::datasourceId,
                                            Collectors.mapping(Version::key, Collectors.toSet())));
            if (groups.isEmpty() || !permissions.has(user, PermissionEnum.SEMANTIC_METRIC_READ))
                return Set.of();
            var versions = new HashSet<Version>();
            groups.forEach(
                    (id, keys) -> {
                        var scope = dataPermissions.loadScope(user, id);
                        for (var resolution :
                                definitions.readableDefinitions(
                                        id, List.copyOf(keys), scope, false)) {
                            versions.add(
                                    new Version(
                                            id,
                                            resolution.root().getMetricKey(),
                                            choices.definitionHash(resolution)));
                        }
                    });
            return versions;
        }
    }
}
