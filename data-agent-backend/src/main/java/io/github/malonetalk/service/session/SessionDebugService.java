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
package io.github.malonetalk.service.session;

import io.github.malonetalk.model.bo.SessionDebugMessageBo;
import io.github.malonetalk.model.bo.UserContextBo;
import java.util.List;

/** 会话调试业务契约；实现与事务边界位于 impl 包。 */
public interface SessionDebugService {

    /** 按 user 的会话读取范围校验归属，返回独立于 SDK 类型的调试消息；调用入口须事先检查会话调试权限。 */
    List<SessionDebugMessageBo> messages(String sessionId, UserContextBo user);
}
