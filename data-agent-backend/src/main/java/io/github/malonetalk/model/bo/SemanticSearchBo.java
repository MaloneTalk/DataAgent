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

import java.util.List;

/** 检索词与工具响应。排序阶段只处理授权后的业务语义。 */
public record SemanticSearchBo(List<Keyword> terms, int topK) {
    public record Keyword(String text, List<String> pairs) {}

    public record Match(int score, List<String> columns) {}

    public record ColumnMatch(ColumnPromptResponse column, int score) {}

    /** 主表结构只包含当前可读字段，完整组合键和可用直连关系。 */
    public record Schema(
            List<ColumnPromptResponse> columns,
            List<String> businessKeyColumns,
            List<TableRelationPromptResponse> relations) {}
}
