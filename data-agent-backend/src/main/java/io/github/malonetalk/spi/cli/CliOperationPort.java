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

import io.github.malonetalk.model.bo.CliOperationDefinitionBo;
import io.github.malonetalk.model.vo.BaseVo;
import java.util.List;
import java.util.Map;

/** 外部 CLI 维护操作发现与调用端口，隔离 HTTP 入口和底层操作注册实现。 */
public interface CliOperationPort {

    /** 返回全部已注册维护操作的名称、说明、只读标记和参数结构。 */
    List<CliOperationDefinitionBo> list();

    /** 按稳定操作名返回单个操作定义；不存在时抛出资源不存在异常。 */
    CliOperationDefinitionBo describe(String name);

    /** 绑定输入并通过 Spring 代理调用对应操作，返回 Controller 的 BaseVo 结果。 */
    BaseVo invoke(String name, Map<String, Object> input);
}
