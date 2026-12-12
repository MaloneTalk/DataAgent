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

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import io.github.malonetalk.config.properties.ResultSnapshotProperties;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.infrastructure.result.ResultSnapshotFileStore;
import io.github.malonetalk.mapper.ResultSnapshotMapper;
import io.github.malonetalk.model.bo.QuerySnapshotBo;
import io.github.malonetalk.model.bo.ToolCallContext;
import io.github.malonetalk.model.converter.ResultSnapshotConverter;
import io.github.malonetalk.model.po.ResultSnapshotPo;
import io.github.malonetalk.service.asset.ResultSnapshotService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 协调结果发布、归属与过期策略；文件写入和记录转换由各自的专用组件承担。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ResultSnapshotServiceImpl implements ResultSnapshotService {
    private final ResultSnapshotMapper mapper;
    private final ResultSnapshotProperties properties;
    private final ResultSnapshotFileStore files;
    private final ResultSnapshotConverter converter;

    @Override
    public Map<String, Object> save(QuerySnapshotBo snapshot, ToolCallContext context) {
        return save(snapshot, context, Optional.empty());
    }

    @Override
    public Map<String, Object> save(
            QuerySnapshotBo snapshot, ToolCallContext context, Optional<Path> exportFile) {
        var result = snapshot.result();
        if (result.rows().size() > properties.getMaxRows()
                || result.totalRows() != result.rows().size())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
        Path directory = files.directory(snapshot.resultId());
        boolean created = false;
        boolean published = false;
        try {
            Files.createDirectories(directory.getParent());
            Files.createDirectory(directory);
            created = true;
            long bytes = files.writeRows(directory, result);
            ResultSnapshotPo record =
                    converter.toRecord(snapshot, context, bytes, expiry(snapshot));
            if (record.getMetadataJson().getBytes(StandardCharsets.UTF_8).length
                    > properties.getMaxBytes())
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
            if (exportFile.isPresent())
                record.setOutputFormat(files.copyExport(exportFile.get(), directory));
            requireLive(record);
            if (mapper.insert(record) != 1) {
                throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                        .message("Failed to save analysis result.")
                        .toException();
            }
            published = true;
            return Map.of(
                    "resultId",
                    snapshot.resultId(),
                    "storedExternally",
                    true,
                    "returnedRows",
                    result.totalRows(),
                    "truncated",
                    result.truncated());
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to store analysis result.")
                    .cause(exception)
                    .toException();
        } finally {
            // 文件与数据库不能共享事务：只有记录发布成功才保留文件，失败时进行补偿清理。
            if (created && !published) files.removeFiles(directory);
        }
    }

    /** 派生结果不能延长来源结果的有效期。 */
    private LocalDateTime expiry(QuerySnapshotBo snapshot) {
        LocalDateTime configured = LocalDateTime.now().plusHours(properties.getTtlHours());
        return Optional.ofNullable(snapshot.expiresAt())
                .map(LocalDateTime::parse)
                .filter(parentExpiry -> parentExpiry.isBefore(configured))
                .orElse(configured);
    }

    @Override
    public Optional<QuerySnapshotBo> findMetadata(String resultId, ToolCallContext context) {
        if (!files.isResultId(resultId)) return Optional.empty();
        return Optional.ofNullable(mapper.selectById(resultId))
                .map(
                        record -> {
                            if (!record.getUserId().equals(context.userId())
                                    || !record.getSessionId().equals(context.sessionId())) {
                                throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                        .toException();
                            }
                            return describe(record);
                        });
    }

    @Override
    public QuerySnapshotBo describe(ResultSnapshotPo record) {
        requireLive(record);
        try {
            return converter.toSnapshot(record);
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to read result metadata.")
                    .cause(exception)
                    .toException();
        }
    }

    @Override
    public ResultSnapshotPo requireOwned(String resultId, int userId) {
        if (!files.isResultId(resultId))
            throw BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND).toException();
        var record =
                Optional.ofNullable(mapper.selectById(resultId))
                        .filter(value -> value.getUserId() == userId)
                        .orElseThrow(
                                () ->
                                        BusinessErrorBuilder.forType(ErrorType.RESOURCE_NOT_FOUND)
                                                .toException());
        requireLive(record);
        return record;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    @Override
    public void cleanExpired() {
        purgeExpiredRecords();
        purgeOrphanFiles();
    }

    /** 文件删除成功后才清除元数据，失败记录留待下一轮重试。 */
    private void purgeExpiredRecords() {
        for (var record :
                mapper.selectList(
                        Wrappers.<ResultSnapshotPo>lambdaQuery()
                                .select(ResultSnapshotPo::getId)
                                .le(ResultSnapshotPo::getExpiresAt, LocalDateTime.now())
                                .last("LIMIT 100"))) {
            if (files.removeFiles(files.directory(record.getId())))
                mapper.purgeById(record.getId());
        }
    }

    /** 发布前中断可能留下孤立目录；只清理超过 TTL 且没有记录的目录。 */
    private void purgeOrphanFiles() {
        Path root = properties.getDirectory().toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) return;
        try (var directories = Files.list(root)) {
            var candidates =
                    directories
                            .filter(value -> files.isResultId(value.getFileName().toString()))
                            .iterator();
            int removed = 0;
            while (candidates.hasNext() && removed < 100) {
                Path path = candidates.next();
                if (Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS)
                                .toInstant()
                                .isBefore(
                                        Instant.now()
                                                .minusSeconds(properties.getTtlHours() * 3600L))
                        && mapper.selectById(path.getFileName().toString()) == null) {
                    if (files.removeFiles(path)) removed++;
                }
            }
        } catch (IOException exception) {
            log.warn("Failed to clean orphan analysis results", exception);
        }
    }

    private void requireLive(ResultSnapshotPo record) {
        if (!record.getExpiresAt().isAfter(LocalDateTime.now()))
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE).toException();
    }
}
