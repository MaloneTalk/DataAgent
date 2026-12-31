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
package io.github.malonetalk.model.bo;

import java.util.Objects;
import lombok.Builder;

/** 导出已完成授权的结果快照；身份和取消句柄取自 context，不再次执行来源 SQL。 */
@Builder
public record TableExportCommandBo(
        ToolCallContext context, QuerySnapshotBo snapshot, String title) {
    public TableExportCommandBo {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(snapshot, "snapshot");
    }
}
