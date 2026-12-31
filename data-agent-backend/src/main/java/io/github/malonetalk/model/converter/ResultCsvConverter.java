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

import io.github.malonetalk.model.bo.QueryResult;
import java.io.BufferedWriter;
import java.io.IOException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.stereotype.Component;

/** 将已保存的查询或 Python 结果转换为 CSV，不重新查询数据或改变结果顺序。 */
@Component
public class ResultCsvConverter {

    /** 按快照列顺序写入调用方管理的流，保留 BOM、转义和公式防护，不复制整份 CSV。 */
    public void write(QueryResult result, BufferedWriter writer, Runnable checkCancelled)
            throws IOException {
        checkCancelled.run();
        writer.write('\ufeff');
        writeRow(writer, result.columns());
        for (var row : result.rows()) {
            checkCancelled.run();
            writeRow(writer, result.columns().stream().map(row::get).toList());
        }
        checkCancelled.run();
    }

    private void writeRow(BufferedWriter writer, List<?> values) throws IOException {
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) writer.write(',');
            writer.write(csvCell(text(values.get(index))));
        }
        writer.newLine();
    }

    private String text(Object value) {
        if (value == null) return "";
        if (value instanceof byte[] bytes) return "0x" + HexFormat.of().formatHex(bytes);
        // 保留小数精度和指数表示，避免将 Python 的极大指数数值展开为巨量文本。
        return value.toString();
    }

    private String csvCell(String value) {
        String safeValue = preventFormulaInjection(value);
        if (safeValue.contains(",")
                || safeValue.contains("\"")
                || safeValue.contains("\n")
                || safeValue.contains("\r")) {
            return "\"" + safeValue.replace("\"", "\"\"") + "\"";
        }
        return safeValue;
    }

    private String preventFormulaInjection(String value) {
        String checkValue = value.stripLeading();
        if (checkValue.isEmpty()) return value;
        char first = checkValue.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' ? "'" + value : value;
    }
}
