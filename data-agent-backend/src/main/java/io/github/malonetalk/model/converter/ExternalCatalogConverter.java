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

import io.github.malonetalk.enums.AgentClient;
import io.github.malonetalk.model.bo.AgentToolDefinitionBo;
import io.github.malonetalk.model.bo.CliOperationDefinitionBo;
import io.github.malonetalk.model.vo.AgentToolVo;
import io.github.malonetalk.model.vo.CliOperationVo;
import java.util.List;

/** 将外部 Agent 工具和维护操作定义转换为按客户端适配的响应 VO。 */
public final class ExternalCatalogConverter {
    private ExternalCatalogConverter() {}

    /** 转换全部问数工具；描述中的工具名引用按客户端替换。 */
    public static List<AgentToolVo> toToolVos(
            List<AgentToolDefinitionBo> tools, AgentClient client) {
        List<String> toolNames = tools.stream().map(AgentToolDefinitionBo::name).toList();
        return tools.stream()
                .map(
                        tool ->
                                new AgentToolVo(
                                        tool.name(),
                                        ClientToolPresentationConverter.toolClientName(
                                                client, tool.name()),
                                        ClientToolPresentationConverter.adaptDescription(
                                                client, tool.description(), toolNames, List.of()),
                                        tool.parameters()))
                .toList();
    }

    /** 转换全部语义维护操作；操作名引用按客户端替换。 */
    public static List<CliOperationVo> toOperationVos(
            List<CliOperationDefinitionBo> operations, AgentClient client) {
        List<String> operationNames =
                operations.stream().map(CliOperationDefinitionBo::name).toList();
        return operations.stream()
                .map(operation -> toOperationVoWithNames(operation, client, operationNames))
                .toList();
    }

    /** 转换单个语义维护操作；需传入完整操作列表以替换描述中的操作名引用。 */
    public static CliOperationVo toOperationVo(
            CliOperationDefinitionBo operation,
            AgentClient client,
            List<CliOperationDefinitionBo> allOperations) {
        List<String> operationNames =
                allOperations.stream().map(CliOperationDefinitionBo::name).toList();
        return toOperationVoWithNames(operation, client, operationNames);
    }

    private static CliOperationVo toOperationVoWithNames(
            CliOperationDefinitionBo operation, AgentClient client, List<String> operationNames) {
        return new CliOperationVo(
                operation.name(),
                ClientToolPresentationConverter.operationClientName(client, operation.name()),
                ClientToolPresentationConverter.adaptDescription(
                        client, operation.description(), List.of(), operationNames),
                operation.readOnly(),
                operation.constraints(),
                operation.parameters());
    }
}
