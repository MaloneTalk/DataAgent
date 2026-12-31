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

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.malonetalk.model.vo.BatchQueryVo;
import java.util.List;
import java.util.function.Function;

/** MyBatis-Plus 分页对象到统一分页 VO 的转换（与具体业务无关）。 */
public final class BatchQueryConverter {

    private BatchQueryConverter() {}

    /** 将业务分页记录原样放入统一 HTTP 分页响应。 */
    public static <T> BatchQueryVo<T> toVo(IPage<T> page) {
        return toVo(page, Function.identity());
    }

    /** 保留业务分页范围并转换本页记录，统一计算 HTTP 分页导航字段。 */
    public static <T, R> BatchQueryVo<R> toVo(IPage<T> page, Function<T, R> converter) {
        long total = Math.max(0L, page.getTotal());
        long totalPages = total == 0L ? 0L : (total + page.getSize() - 1) / page.getSize();
        return new BatchQueryVo<>(
                (int) page.getCurrent(),
                (int) page.getSize(),
                total,
                (int) totalPages,
                totalPages > 0 && page.getCurrent() > 1,
                totalPages > 0 && page.getCurrent() < totalPages,
                page.getRecords() == null
                        ? List.of()
                        : page.getRecords().stream().map(converter).toList());
    }
}
