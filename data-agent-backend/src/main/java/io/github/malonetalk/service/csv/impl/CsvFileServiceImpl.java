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
package io.github.malonetalk.service.csv.impl;

import static io.github.malonetalk.common.CsvLimits.MAX_COLUMNS;
import static io.github.malonetalk.common.CsvLimits.MAX_NAME_LENGTH;

import io.github.malonetalk.config.CsvImportConfig;
import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.CsvPreviewBo;
import io.github.malonetalk.model.converter.CsvSchemaConverter;
import io.github.malonetalk.model.dto.CsvColumnDto;
import io.github.malonetalk.model.dto.CsvParseOptions;
import io.github.malonetalk.service.csv.CsvFileService;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class CsvFileServiceImpl implements CsvFileService {
    private static final long MAX_FILE_BYTES = 50L * 1024 * 1024;
    private static final int MAX_CELL_BYTES = 16 * 1024;
    private static final int INFERENCE_ROWS = 1000;
    private static final int PREVIEW_ROWS = 20;
    private final CsvImportConfig config;
    private final CsvSchemaConverter converter;

    @Override
    public String save(String id, MultipartFile file) throws Exception {
        if (file.isEmpty() || file.getSize() > MAX_FILE_BYTES)
            throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                    .message("文件必须在 1 字节到 50 MiB 之间。")
                    .toException();
        Files.createDirectories(config.getDirectory());
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (var input = new DigestInputStream(file.getInputStream(), digest);
                var output = Files.newOutputStream(path(id))) {
            byte[] buffer = new byte[8192];
            long count = 0;
            for (int length; (length = input.read(buffer)) != -1; ) {
                count += length;
                if (count > MAX_FILE_BYTES)
                    throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                            .message("文件超过 50 MiB。")
                            .toException();
                output.write(buffer, 0, length);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    @Override
    public void verify(String id, String expectedHash) throws Exception {
        if (Files.size(path(id)) > MAX_FILE_BYTES)
            throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                    .message("文件超过 50 MiB。")
                    .toException();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (var input = new DigestInputStream(Files.newInputStream(path(id)), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        if (!expectedHash.equals(HexFormat.of().formatHex(digest.digest())))
            throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                    .message("上传文件发生变化，请重新上传。")
                    .toException();
    }

    @Override
    public Path path(String id) {
        if (!id.matches("[a-f0-9]{32}"))
            throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                    .message("无效的导入 ID。")
                    .toException();
        return config.getDirectory().toAbsolutePath().normalize().resolve(id + ".csv");
    }

    @Override
    public void delete(String id) throws IOException {
        Files.deleteIfExists(path(id));
    }

    @Override
    public CSVParser open(String id, CsvParseOptions options) throws IOException {
        if (options.encoding() == null
                || options.delimiter() == null
                || !Set.of("UTF-8", "GB18030").contains(options.encoding())
                || !Set.of(",", ";", "\t").contains(options.delimiter()))
            throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                    .message("不支持的编码或分隔符。")
                    .toException();
        Reader reader =
                new InputStreamReader(
                        Files.newInputStream(path(id)),
                        Charset.forName(options.encoding())
                                .newDecoder()
                                .onMalformedInput(CodingErrorAction.REPORT)
                                .onUnmappableCharacter(CodingErrorAction.REPORT));
        PushbackReader input = new PushbackReader(reader, 1);
        try {
            int first = input.read();
            if (first != -1 && first != 0xFEFF) input.unread(first);
            return CSVFormat.RFC4180
                    .builder()
                    .setDelimiter(options.delimiter().charAt(0))
                    .setIgnoreEmptyLines(true)
                    .get()
                    .parse(input);
        } catch (Exception e) {
            input.close();
            throw e;
        }
    }

    @Override
    public CsvPreviewBo preview(String id, CsvParseOptions options) throws IOException {
        try (CSVParser parser = open(id, options)) {
            var iterator = parser.iterator();
            if (!iterator.hasNext())
                throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                        .message("CSV 没有数据。")
                        .toException();
            CSVRecord first = iterator.next();
            validateAndMeasure(first, first.size());
            List<String> names = new ArrayList<>();
            List<List<String>> sample = new ArrayList<>();
            for (int i = 0; i < first.size(); i++) {
                String name =
                        options.header() && !first.get(i).isBlank() ? first.get(i) : "字段" + (i + 1);
                if (name.length() > MAX_NAME_LENGTH)
                    throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                            .message("表头不能超过 " + MAX_NAME_LENGTH + " 字。")
                            .toException();
                names.add(name);
            }
            if (!options.header()) sample.add(first.toList());
            while (sample.size() < INFERENCE_ROWS && iterator.hasNext()) {
                CSVRecord record = iterator.next();
                validateAndMeasure(record, names.size());
                sample.add(record.toList());
            }
            if (sample.isEmpty())
                throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                        .message("CSV 只有表头，没有数据记录。")
                        .toException();
            List<CsvColumnDto> columns = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) {
                final int index = i;
                columns.add(
                        converter.infer(
                                i,
                                names.get(i),
                                sample.stream().map(row -> row.get(index)).toList(),
                                options.emptyAsNull()));
            }
            return new CsvPreviewBo(columns, sample.stream().limit(PREVIEW_ROWS).toList());
        } catch (IOException | UncheckedIOException e) {
            throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                    .message("无法解析 CSV，请检查文件编码、分隔符和引号格式。")
                    .toException();
        }
    }

    /** Validates record limits and returns UTF-8 payload bytes for import batch sizing. */
    @Override
    public long validateAndMeasure(CSVRecord record, int columns) {
        if (columns < 1 || columns > MAX_COLUMNS || record.size() != columns)
            throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                    .message(
                            "第 "
                                    + record.getRecordNumber()
                                    + " 条记录列数不一致，最多允许 "
                                    + MAX_COLUMNS
                                    + " 列。")
                    .toException();
        long bytes = 0;
        for (int i = 0; i < record.size(); i++) {
            int cellBytes = record.get(i).getBytes(StandardCharsets.UTF_8).length;
            if (cellBytes > MAX_CELL_BYTES)
                throw BusinessErrorBuilder.forType(ErrorType.CSV_FILE_INVALID)
                        .message(
                                "第 "
                                        + record.getRecordNumber()
                                        + " 条记录，第 "
                                        + (i + 1)
                                        + " 列超过 16 KiB。")
                        .toException();
            bytes += cellBytes;
        }
        return bytes;
    }
}
