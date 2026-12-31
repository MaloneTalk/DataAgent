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

import io.github.malonetalk.exception.BusinessErrorBuilder;
import io.github.malonetalk.exception.ErrorType;

/** 分页请求的默认值和大小限制，不承载业务记录或 HTTP 响应字段。 */
public final class PageQueryUtils {
    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private PageQueryUtils() {}

    /** 未指定页码时使用第一页，并拒绝非正页码。 */
    public static int resolvePage(Integer page) {
        int resolvedPage = page == null ? DEFAULT_PAGE : page;
        if (resolvedPage < 1) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("page must be greater than or equal to 1.")
                    .toException();
        }
        return resolvedPage;
    }

    /** 未指定页大小时使用 20，限制每页最多 100 条。 */
    public static int resolvePageSize(Integer pageSize) {
        int resolvedPageSize = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
        if (resolvedPageSize < 1) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("pageSize must be greater than or equal to 1.")
                    .toException();
        }
        if (resolvedPageSize > MAX_PAGE_SIZE) {
            throw BusinessErrorBuilder.forType(ErrorType.BAD_REQUEST)
                    .message("pageSize must be less than or equal to 100.")
                    .toException();
        }
        return resolvedPageSize;
    }
}
