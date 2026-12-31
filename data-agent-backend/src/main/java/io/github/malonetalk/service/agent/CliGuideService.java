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
package io.github.malonetalk.service.agent;

import io.github.malonetalk.enums.AgentClient;
import java.util.List;

/** 外部 Agent 使用的只读指南与兼容版本契约。 */
public interface CliGuideService {
    /**
     * 返回面向外部 Agent 的问数指南，只描述当前外部接口已暴露的能力与契约。
     *
     * @param client 请求客户端类型，决定指南中的工具引用与示例格式
     * @return 对应客户端使用的问数指南内容
     */
    String skill(AgentClient client);

    /**
     * 返回后端要求对应客户端的最低正式版本号。
     *
     * @param client 客户端类型，决定返回 CLI 还是 DSH 插件最低版本
     * @return 对应客户端的最低兼容版本
     */
    String minVersion(AgentClient client);

    /** 返回当前外部 CLI 能力标识列表，供 CLI 判断服务端是否支持可选功能。 */
    List<String> features();
}
