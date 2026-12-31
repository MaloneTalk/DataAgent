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
package io.github.malonetalk.service.datasource;

import io.github.malonetalk.model.po.DatasourcePo;

/** 数据源写锁业务契约；实现与事务边界位于 impl 包。 */
public interface DatasourceWriteLockService {

    /** 在当前写事务中锁定数据源行，串行化该数据源的协同修改；不存在时拒绝。 */
    DatasourcePo lock(Integer datasourceId);
}
