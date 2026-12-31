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
package io.github.malonetalk.service.asset;

import io.github.malonetalk.model.bo.AccessScope;

/** 报告业务契约；实现与事务边界位于 impl 包。 */
public interface ReportService {

    /**
     * 校验 sessionId、标题和正文均非空后，将报告关联到该会话并保存，返回新报告 ID。
     * 调用方负责提前校验会话访问范围及正文中的结果引用，本方法不解析图表或执行 SQL。
     */
    int create(String sessionId, String title, String content);

    /**
     * 查找报告并确认其所属会话在 scope 的访问范围内，再按项目的逻辑删除规则删除报告。
     * 报告不存在、已经删除或会话不可访问时拒绝，不删除来源查询快照。
     */
    void deleteById(Integer id, AccessScope scope);
}
