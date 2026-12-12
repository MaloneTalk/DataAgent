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
package io.github.malonetalk.model.bo;

import io.github.malonetalk.model.po.DatasourcePo;
import java.util.Objects;
import lombok.Builder;

/** 导出所需的业务输入；权限身份和取消句柄统一取自 context，不由调用方分别拼装。 */
@Builder
public record TableExportCommandBo(
        ToolCallContext context, DatasourcePo datasource, String title, String sql) {
    public TableExportCommandBo {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(datasource, "datasource");
    }
}
