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
package io.github.malonetalk.service.cli;

import io.github.malonetalk.model.bo.CliOperationDefinitionBo;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 外部 CLI 维护操作发现与调用业务契约。 */
public interface CliOperationService {

    /** 返回全部已注册维护操作的名称、说明、只读标记和参数结构。 */
    List<CliOperationDefinitionBo> list();

    /** 按稳定操作名返回单个操作定义；不存在时抛出资源不存在异常。 */
    CliOperationDefinitionBo describe(String name);

    /**
     * 绑定输入并通过 Spring 代理调用已注册的维护操作。
     *
     * @param name 已注册的操作名
     * @param input 操作的路径参数和请求字段
     * @return 维护操作的返回值，无响应内容时为空
     */
    Optional<Object> invoke(String name, Map<String, Object> input);
}
