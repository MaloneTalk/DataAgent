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
package io.github.malonetalk.spi.cli;

import io.github.malonetalk.model.bo.ToolCallContext;

/** 外部 CLI 指标澄清操作端口，隔离基础设施适配与指标服务实现。 */
public interface MetricClarificationPort {
    /** 接收外部客户端的显式指标选择，候选变化时返回 false。 */
    boolean confirmChoice(ToolCallContext context, String metricKey);

    /** 要求当前会话没有未完成的指标澄清，否则阻止后续数据操作。 */
    void requireResolved(ToolCallContext context);
}
