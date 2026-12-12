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
package io.github.malonetalk.service.datasource;

import io.github.malonetalk.enums.DatasourceTestStatus;
import io.github.malonetalk.enums.Status;
import io.github.malonetalk.model.dto.DatasourceDto;

/** 数据源维护业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceService {

    /** 校验并保存数据源维护配置。 */
    void save(DatasourceDto request);

    /** 校验业务约束并更新数据源维护记录。 */
    void update(Integer id, DatasourceDto request);

    /** 校验业务约束后删除指定 ID 的记录。 */
    void deleteById(Integer id);

    /** 记录连接检查结果，不修改数据源的启停状态。 */
    void updateTestStatus(Integer id, DatasourceTestStatus status);

    /** 校验状态切换条件并更新启停状态。 */
    void updateStatus(Integer id, Status status);
}
