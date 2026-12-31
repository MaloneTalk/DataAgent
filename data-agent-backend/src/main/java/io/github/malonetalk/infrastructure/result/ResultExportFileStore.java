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
package io.github.malonetalk.infrastructure.result;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.QueryResult;
import io.github.malonetalk.model.bo.ResultDownloadBo;
import io.github.malonetalk.model.bo.ResultExportAttachmentBo;
import io.github.malonetalk.model.bo.ResultExportFormat;
import io.github.malonetalk.model.bo.ResultSnapshotMetadataBo;
import io.github.malonetalk.model.converter.ResultCsvConverter;
import io.github.malonetalk.properties.ResultSnapshotProperties;
import java.io.BufferedWriter;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.stereotype.Component;

/** 管理会话快照的初始附件及后续导出；不写数据库，不改变数据行和来源权限。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ResultExportFileStore {
    private final ResultSnapshotFileStore snapshots;
    private final ResultSnapshotProperties properties;
    private final ResultCsvConverter converter;
    private final ObjectMapper objectMapper;

    public String copyExport(Path file, String sessionId, String resultId) throws IOException {
        Path directory = requireExistingDirectory(sessionId, resultId);
        String name = file.getFileName().toString();
        String format = name.startsWith("result.") ? name.substring(7) : "";
        if (!ResultExportFormat.SUPPORTED.contains(format)
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Invalid result export file.")
                    .toException();
        }
        if (Files.size(file) > properties.getMaxBytes())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
        Files.copy(file, directory.resolve(name));
        return format;
    }

    public ResultDownloadBo openDownload(String sessionId, String resultId, String format) {
        Path file = requireFile(sessionId, resultId, format);
        try {
            long size = Files.size(file);
            return new ResultDownloadBo(
                    new InputStreamResource(Files.newInputStream(file)), size, format);
        } catch (NoSuchFileException exception) {
            throw unavailable();
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to open result export.")
                    .cause(exception)
                    .toException();
        }
    }

    /** 在元信息发布前生成初始 CSV；沿用快照行数上限，调用方负责随后发布元信息或清理目录。 */
    public void writeInitialCsv(
            String sessionId, String resultId, QueryResult result, Runnable checkCancelled)
            throws IOException {
        if (result.rows().size() > properties.getMaxRows())
            throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED).toException();
        Path directory = requireExistingDirectory(sessionId, resultId);
        Path part = Files.createTempFile(directory, "initial-csv-", ".part");
        try {
            writeCsv(part, result, checkCancelled);
            checkCancelled.run();
            requireExistingDirectory(sessionId, resultId);
            Files.move(
                    part,
                    directory.resolve("result.csv"),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            removePart(part);
        }
    }

    /** 先完整写入临时文件再原子替换 CSV 与展示描述，重复导出复用原 resultId。 */
    public ResultExportAttachmentBo publishCsv(
            String sessionId,
            String resultId,
            QueryResult result,
            String title,
            Runnable checkCancelled)
            throws IOException {
        Path directory = requireDirectory(sessionId, resultId);
        Path dataPart = Files.createTempFile(directory, "export-csv-", ".part");
        Path descriptionPart = dataPart.resolveSibling(dataPart.getFileName() + ".json");
        try {
            writeCsv(dataPart, result, checkCancelled);
            var attachment = new ResultExportAttachmentBo("csv", title, LocalDateTime.now());
            objectMapper.writeValue(descriptionPart.toFile(), attachment);
            checkCancelled.run();
            requireDirectory(sessionId, resultId);
            Files.move(
                    dataPart,
                    directory.resolve("result.csv"),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            Files.move(
                    descriptionPart,
                    directory.resolve("export-csv.json"),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            return attachment;
        } finally {
            removePart(dataPart);
            removePart(descriptionPart);
        }
    }

    /** 读取固定格式文件；调用方必须先校验用户、会话归属和当前数据权限。 */
    public Path requireFile(String sessionId, String resultId, String format) {
        requireFormat(format);
        Path file = requireDirectory(sessionId, resultId).resolve("result." + format);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw unavailable();
        return file;
    }

    /** 列出已有附件；Python 初始导出没有独立描述时使用默认标题，不需要重写快照元信息。 */
    public List<ResultExportAttachmentBo> listAttachments(ResultSnapshotMetadataBo metadata) {
        Path directory = requireDirectory(metadata.sessionId(), metadata.resultId());
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(
                        directory.resolve("metadata.json"), LinkOption.NOFOLLOW_LINKS))
            return List.of();
        List<ResultExportAttachmentBo> attachments = new ArrayList<>();
        for (String format : ResultExportFormat.SUPPORTED) {
            Path file = directory.resolve("result." + format);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
            Path description = directory.resolve("export-" + format + ".json");
            try {
                if (Files.isRegularFile(description, LinkOption.NOFOLLOW_LINKS)) {
                    if (Files.size(description) > 16_384) continue;
                    var attachment =
                            objectMapper.readValue(
                                    description.toFile(), ResultExportAttachmentBo.class);
                    if (format.equals(attachment.format()) && attachment.createdAt() != null)
                        attachments.add(attachment);
                } else if (format.equals(metadata.outputFormat())) {
                    LocalDateTime created =
                            LocalDateTime.ofInstant(
                                    Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS)
                                            .toInstant(),
                                    ZoneId.systemDefault());
                    attachments.add(
                            new ResultExportAttachmentBo(format, "分析结果." + format, created));
                }
            } catch (IOException exception) {
                log.error(
                        "Failed to read result attachment {} ({})",
                        metadata.resultId(),
                        format,
                        exception);
            }
        }
        return attachments;
    }

    /** 只移除指定附件及其展示描述；rows.jsonl、metadata.json 和其他格式继续保留。 */
    public void deleteAttachment(String sessionId, String resultId, String format)
            throws IOException {
        Path file = requireFile(sessionId, resultId, format);
        Files.delete(file);
        Files.deleteIfExists(file.getParent().resolve("export-" + format + ".json"));
    }

    /** 将结果按统一 CSV 规则写入调用方提供的流，应用字节上限和不关闭底层流。 */
    public void writeCsv(OutputStream output, QueryResult result, Runnable checkCancelled)
            throws IOException {
        var writer =
                new BufferedWriter(
                        new OutputStreamWriter(
                                new LimitedOutputStream(output, properties.getMaxBytes()),
                                StandardCharsets.UTF_8));
        converter.write(result, writer, checkCancelled);
        writer.flush();
    }

    private void writeCsv(Path file, QueryResult result, Runnable checkCancelled)
            throws IOException {
        try (var writer =
                new BufferedWriter(
                        new OutputStreamWriter(
                                new LimitedOutputStream(
                                        Files.newOutputStream(file), properties.getMaxBytes()),
                                StandardCharsets.UTF_8))) {
            converter.write(result, writer, checkCancelled);
        }
    }

    private Path requireDirectory(String sessionId, String resultId) {
        try {
            return snapshots.publishedDirectory(sessionId, resultId);
        } catch (IOException exception) {
            throw BusinessErrorBuilder.forType(ErrorType.OPERATION_FAILED)
                    .message("Failed to read result metadata.")
                    .cause(exception)
                    .toException();
        }
    }

    private Path requireExistingDirectory(String sessionId, String resultId) {
        Path directory = snapshots.directory(sessionId, resultId);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) throw unavailable();
        return directory;
    }

    private void requireFormat(String format) {
        if (format == null || !ResultExportFormat.SUPPORTED.contains(format))
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("Export format must be csv, xlsx or json.")
                    .toException();
    }

    private RuntimeException unavailable() {
        return BusinessErrorBuilder.forType(ErrorType.RESULT_UNAVAILABLE)
                .message("Result file is unavailable. Export the source result again.")
                .toException();
    }

    private void removePart(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException exception) {
            log.error("Failed to remove temporary export file {}", file.getFileName(), exception);
        }
    }

    /** 对编码后的 CSV 字节计数，避免格式转换扩大内容后绕过原快照大小上限。 */
    private static final class LimitedOutputStream extends FilterOutputStream {
        private final long limit;
        private long written;

        private LimitedOutputStream(OutputStream output, long limit) {
            super(output);
            this.limit = limit;
        }

        @Override
        public void write(int value) throws IOException {
            charge(1);
            out.write(value);
        }

        @Override
        public void write(byte[] values, int offset, int length) throws IOException {
            charge(length);
            out.write(values, offset, length);
        }

        private void charge(int bytes) {
            if (written + bytes > limit)
                throw BusinessErrorBuilder.forType(ErrorType.RESULT_LIMIT_EXCEEDED)
                        .message(
                                "CSV exceeds the configured byte limit. Filter the result before"
                                        + " exporting.")
                        .toException();
            written += bytes;
        }
    }
}
