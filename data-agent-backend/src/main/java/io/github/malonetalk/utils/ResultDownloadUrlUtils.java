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
package io.github.malonetalk.utils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 生成携带会话标识的结果附件下载地址，统一处理查询参数编码。 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ResultDownloadUrlUtils {
    /** 将会话、结果和导出格式组合为统一下载入口，查询参数使用 UTF-8 编码。 */
    public static String resultDownload(String sessionId, String resultId, String format) {
        return "/api/results/"
                + resultId
                + "/download?format="
                + URLEncoder.encode(format, StandardCharsets.UTF_8)
                + "&sessionId="
                + URLEncoder.encode(sessionId, StandardCharsets.UTF_8);
    }
}
