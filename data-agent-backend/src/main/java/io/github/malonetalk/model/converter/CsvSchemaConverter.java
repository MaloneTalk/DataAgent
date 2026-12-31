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

import static io.github.malonetalk.common.CsvLimits.MAX_COLUMNS;
import static io.github.malonetalk.common.CsvLimits.MAX_NAME_LENGTH;

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;
import io.github.malonetalk.model.bo.CsvPreviewBo;
import io.github.malonetalk.model.dto.CsvColumnDto;
import io.github.malonetalk.utils.DateTimeUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class CsvSchemaConverter {
    /**
     * 将已校验的行样本按列归集并推断字段类型，再组装指定行数的预览。
     * 文件、表头与行宽校验由调用方完成；所有样本参与类型推断，仅返回的展示行受 previewRows 限制。
     */
    public CsvPreviewBo toPreview(
            List<String> names, List<List<String>> sample, boolean emptyAsNull, int previewRows) {
        List<CsvColumnDto> columns = new ArrayList<>();
        for (int index = 0; index < names.size(); index++) {
            final int columnIndex = index;
            List<String> values = sample.stream().map(row -> row.get(columnIndex)).toList();
            columns.add(infer(index, names.get(index), values, emptyAsNull));
        }
        return new CsvPreviewBo(columns, sample.stream().limit(previewRows).toList());
    }

    public void validate(List<CsvColumnDto> columns, int expected) {
        if (columns.size() != expected || expected < 1 || expected > MAX_COLUMNS) {
            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                    .message("字段数量与文件不一致，最多允许 " + MAX_COLUMNS + " 列。")
                    .toException();
        }
        int rowBytes = 0;
        for (int i = 0; i < columns.size(); i++) {
            CsvColumnDto column = columns.get(i);
            if (column.index() != i
                    || column.name() == null
                    || column.name().isBlank()
                    || column.name().length() > MAX_NAME_LENGTH) {
                throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                        .message("字段必须按原文件顺序提交，并填写不超过 " + MAX_NAME_LENGTH + " 字的名称。")
                        .toException();
            }
            sqlType(column);
            rowBytes += "VARCHAR".equals(column.type()) ? column.length() * 4 + 2 : 32;
        }
        if (rowBytes > 60000)
            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                    .message("VARCHAR 字段总长度过大，请将部分字段改为 TEXT。")
                    .toException();
    }

    public String sqlType(CsvColumnDto column) {
        return switch (column.type()) {
            case "BIGINT", "DATE", "DATETIME", "TEXT" -> column.type();
            case "BOOLEAN" -> "TINYINT(1)";
            case "VARCHAR" -> {
                if (column.length() == null || column.length() < 1 || column.length() > 4000)
                    throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                            .message("VARCHAR 长度必须在 1 到 4000 之间。")
                            .toException();
                yield "VARCHAR(" + column.length() + ")";
            }
            case "DECIMAL" -> {
                if (column.precision() == null
                        || column.scale() == null
                        || column.precision() < 1
                        || column.precision() > 65
                        || column.scale() < 0
                        || column.scale() > 30
                        || column.scale() > column.precision())
                    throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                            .message("DECIMAL 精度或小数位数无效。")
                            .toException();
                yield "DECIMAL(" + column.precision() + "," + column.scale() + ")";
            }
            default ->
                    throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                            .message("不支持的字段类型。")
                            .toException();
        };
    }

    public Optional<Object> value(String raw, CsvColumnDto column, boolean emptyAsNull) {
        if (raw.isEmpty() && emptyAsNull) return Optional.empty();
        String text = raw.strip();
        Object value =
                switch (column.type()) {
                    case "VARCHAR" -> {
                        if (raw.codePointCount(0, raw.length()) > column.length())
                            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                                    .message("文本超过 VARCHAR 长度，请改为 TEXT 或增加长度。")
                                    .toException();
                        yield raw;
                    }
                    case "TEXT" -> raw;
                    case "BIGINT" -> {
                        if (!text.matches("[+-]?[0-9]+"))
                            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                                    .message("不是有效整数。")
                                    .toException();
                        yield Long.valueOf(text);
                    }
                    case "DECIMAL" -> {
                        BigDecimal number =
                                new BigDecimal(text)
                                        .setScale(column.scale(), RoundingMode.UNNECESSARY);
                        if (number.precision() > column.precision())
                            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                                    .message("数值超过 DECIMAL 精度。")
                                    .toException();
                        yield number;
                    }
                    case "BOOLEAN" -> {
                        if (!Set.of("true", "false").contains(text.toLowerCase(Locale.ROOT)))
                            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                                    .message("布尔值必须为 true 或 false。")
                                    .toException();
                        yield Boolean.parseBoolean(text);
                    }
                    case "DATE" -> DateTimeUtils.parseMysqlDate(text);
                    case "DATETIME" -> DateTimeUtils.parseMysqlDateTime(text);
                    default ->
                            throw BusinessErrorBuilder.forType(ErrorType.CSV_SCHEMA_INVALID)
                                    .message("不支持的字段类型。")
                                    .toException();
                };
        return Optional.of(value);
    }

    public CsvColumnDto infer(int index, String name, List<String> values, boolean emptyAsNull) {
        List<String> present =
                values.stream()
                        .filter(s -> !emptyAsNull || !s.isEmpty())
                        .map(String::strip)
                        .toList();
        String type = "VARCHAR";
        int scale = 0;
        if (!present.isEmpty()) {
            Set<String> kinds = present.stream().map(this::kind).collect(Collectors.toSet());
            if (kinds.size() == 1) type = kinds.iterator().next();
            else if (Set.of("BIGINT", "DECIMAL").containsAll(kinds)) type = "DECIMAL";
            if ("DECIMAL".equals(type)) {
                scale =
                        present.stream()
                                .map(BigDecimal::new)
                                .mapToInt(n -> Math.max(0, n.scale()))
                                .max()
                                .orElse(0);
                final int decimalScale = scale;
                if (scale > 18
                        || present.stream()
                                .map(BigDecimal::new)
                                .anyMatch(n -> n.precision() - n.scale() > 38 - decimalScale))
                    type = "VARCHAR";
            }
        }
        if ("VARCHAR".equals(type) && values.stream().anyMatch(s -> s.length() > 255))
            type = "TEXT";
        return CsvColumnDto.builder()
                .index(index)
                .name(name)
                .type(type)
                .length(255)
                .precision(38)
                .scale(scale)
                .build();
    }

    private String kind(String text) {
        if (Set.of("true", "false").contains(text.toLowerCase(Locale.ROOT))) return "BOOLEAN";
        if (text.matches("[+-]?[0-9]+")) {
            String digits = text.replaceFirst("^[+-]", "");
            if (digits.length() > 15 || digits.length() > 1 && digits.startsWith("0"))
                return "VARCHAR";
            try {
                Long.parseLong(text);
                return "BIGINT";
            } catch (NumberFormatException ignored) {
                return "VARCHAR";
            }
        }
        if (text.matches("[+-]?[0-9]+[.][0-9]+")) return "DECIMAL";
        try {
            if (text.length() == 10) {
                DateTimeUtils.parseMysqlDate(text);
                return "DATE";
            }
            if (text.length() == 19) {
                DateTimeUtils.parseMysqlDateTime(text);
                return "DATETIME";
            }
        } catch (RuntimeException ignored) {
            // Ambiguous or invalid dates remain text.
        }
        return "VARCHAR";
    }
}
